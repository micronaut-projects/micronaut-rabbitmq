package io.micronaut.rabbitmq.listener

import com.rabbitmq.client.AMQP
import com.rabbitmq.client.Channel
import com.rabbitmq.client.Connection
import com.rabbitmq.client.ConnectionFactory
import com.rabbitmq.client.GetResponse
import io.micronaut.context.annotation.Requires
import io.micronaut.rabbitmq.AbstractRabbitMQTest
import io.micronaut.rabbitmq.annotation.Binding
import io.micronaut.rabbitmq.annotation.Queue
import io.micronaut.rabbitmq.annotation.RabbitClient
import io.micronaut.rabbitmq.annotation.RabbitConnection
import io.micronaut.rabbitmq.annotation.RabbitListener
import io.micronaut.rabbitmq.annotation.RabbitProperty
import io.micronaut.rabbitmq.connect.ChannelPool
import io.micronaut.rabbitmq.exception.RabbitListenerException
import io.micronaut.rabbitmq.exception.RabbitListenerExceptionHandler
import io.micronaut.rabbitmq.intercept.RabbitMQConsumerAdvice

import jakarta.inject.Named
import jakarta.inject.Singleton
import spock.util.concurrent.PollingConditions

import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class AsyncListenerSpec extends AbstractRabbitMQTest {

    private static final List<String> QUEUES = ["async-order", "async-reply", "async-rpc", "async-tagged", "async-void", "async-void-subtype", "async-void-class", "async-failure", "async-deleted", "async-auto", "async-refused", "async-answers", "async-dead"]

    Connection connection
    Channel channel
    // a consumer is replaced five seconds after its channel failed
    PollingConditions recovery = new PollingConditions(timeout: 20)

    void setup() {
        connection = new ConnectionFactory(host: rabbitContainer.host, port: rabbitContainer.getMappedPort(5672)).newConnection()
        channel = connection.createChannel()
        QUEUES.each {
            channel.queueDelete(it)
            // what a listener rejects ends up in the last queue
            channel.queueDeclare(it, false, false, false, ["x-dead-letter-exchange": "", "x-dead-letter-routing-key": "async-dead"] as Map)
        }
        // a listener that held the only thread while it waits would keep the other messages, and replies, from being handled
        startContext("micronaut.executors.consumer.type": "fixed", "micronaut.executors.consumer.n-threads": 1)
    }

    void cleanup() {
        if (applicationContext?.isRunning()) {
            // the context waits for a listener that is not done, also when a condition above has failed
            applicationContext.findBean(AsyncConsumer).ifPresent { it.done.complete(null) }
        }
        applicationContext?.close()
        QUEUES.each { channel.queueDelete(it) }
        connection?.close()
    }

    void "a message is acknowledged once the future of the listener is complete"() {
        given:
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)
        RabbitMQConsumerAdvice advice = applicationContext.getBean(RabbitMQConsumerAdvice)

        when:
        publish("async-order", "first")
        publish("async-order", "second")

        then:
        waitFor {
            assert consumer.received == ["first"]
        }

        when: "there is time to acknowledge it and to deliver the other one"
        sleep(500)

        then:
        consumer.received == ["first"]
        advice.reportActiveTasks().asLong > 0

        when: "the connection is lost before the listener is done"
        applicationContext.getBean(Connection).abort()

        then: "the broker still has both messages"
        waitFor {
            assert channel.messageCount("async-order") == 2
        }

        cleanup:
        consumer.done.complete(null)
    }

    void "the next message is delivered once the future of the listener is complete"() {
        given:
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)
        publish("async-order", "first")
        publish("async-order", "second")
        publish("async-order", "third")
        waitFor {
            assert consumer.received == ["first"]
        }

        when:
        consumer.done.complete(null)

        then:
        waitFor {
            assert consumer.received == ["first", "second", "third"]
            assert applicationContext.getBean(RabbitMQConsumerAdvice).reportActiveTasks().asLong == 0
        }

        when: "the listener is gone"
        applicationContext.close()

        then: "the messages are too"
        channel.messageCount("async-order") == 0
        channel.messageCount("async-dead") == 0
    }

    void "messages that wait are dropped when the connection is lost, as the broker delivers them again"() {
        given:
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)
        publish("async-order", "first")
        publish("async-order", "second")
        RabbitMQConsumerAdvice advice = applicationContext.getBean(RabbitMQConsumerAdvice)
        waitFor {
            assert consumer.received == ["first"]
            assert advice.reportActiveTasks().asLong == 2
        }

        when:
        rabbitContainer.execInContainer("rabbitmqctl", "close_all_connections", "test")

        then: "the clients connect again and the broker delivers both"
        new PollingConditions(timeout: 40, delay: 0.5).eventually {
            assert channel.isOpen()
            assert channel.consumerCount("async-order") == 1
            assert channel.messageCount("async-order") == 0
            // the one that the listener handles, and both that are delivered again
            assert advice.reportActiveTasks().asLong == 3
        }

        when:
        consumer.done.complete(null)

        then:
        waitFor {
            assert applicationContext.getBean(RabbitMQConsumerAdvice).reportActiveTasks().asLong == 0
            assert consumer.received == ["first", "first", "second"]
        }
        consumer.errors.isEmpty()
    }

    void "the channel of a consumer that the broker cancelled is not used by others before the listener is done"() {
        given:
        applicationContext.close()
        startContext("rabbitmq.topology-recovery-enabled": false)
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)
        ChannelPool pool = applicationContext.getBean(ChannelPool)
        publish("async-deleted", "abc")
        waitFor {
            assert consumer.channel != null
        }

        when:
        channel.queueDelete("async-deleted")
        sleep(1000)

        then:
        !pool.channels.contains(consumer.channel)

        when:
        consumer.done.complete(null)

        then:
        waitFor {
            assert pool.channels.contains(consumer.channel)
        }
    }

    void "closing waits for the listener of a consumer that the broker cancelled"() {
        given:
        applicationContext.close()
        startContext("rabbitmq.topology-recovery-enabled": false)
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)
        RabbitMQConsumerAdvice advice = applicationContext.getBean(RabbitMQConsumerAdvice)
        int consumers = advice.consumers.size()
        publish("async-deleted", "abc")
        waitFor {
            assert consumer.channel != null
        }

        when:
        def cancelled = advice.consumers.find { it.queue == "async-deleted" }
        channel.queueDelete("async-deleted")

        then: "it has no consumer once the broker has said so, and is kept while its listener is not done"
        waitFor {
            assert cancelled.consumer == null
        }
        advice.consumers.size() == consumers

        when:
        CompletableFuture<Void> closed = CompletableFuture.runAsync { advice.close() }
        sleep(1000)

        then:
        !closed.isDone()

        when:
        consumer.done.complete(null)
        closed.get(10, TimeUnit.SECONDS)

        then:
        advice.reportActiveTasks().asLong == 0
        advice.consumers.isEmpty()
        consumer.errors.isEmpty()
    }

    void "a consumer that the broker cancelled is forgotten once its listener is done"() {
        given:
        applicationContext.close()
        startContext("rabbitmq.topology-recovery-enabled": false)
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)
        RabbitMQConsumerAdvice advice = applicationContext.getBean(RabbitMQConsumerAdvice)
        int consumers = advice.consumers.size()
        publish("async-deleted", "abc")
        waitFor {
            assert consumer.channel != null
        }

        when:
        channel.queueDelete("async-deleted")
        consumer.done.complete(null)

        then:
        waitFor {
            assert advice.consumers.size() == consumers - 1
        }
    }

    void "a consumer that replaces one whose channel failed waits for the listener"() {
        given:
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)
        publish("async-deleted", "abc")
        waitFor {
            assert consumer.channel != null
        }

        when: "the broker closes the channel, for a message it does not know, and delivers the message again"
        consumer.channel.basicAck(1000, false)

        then:
        recovery.eventually {
            assert !consumer.channel.isOpen()
            assert channel.consumerCount("async-deleted") == 1
            assert channel.messageCount("async-deleted") == 0
        }

        when: "there is time to call the listener"
        sleep(1000)

        then:
        consumer.received == ["abc"]

        when:
        consumer.done.complete(null)

        then:
        waitFor {
            assert consumer.received == ["abc", "abc"]
            assert applicationContext.getBean(RabbitMQConsumerAdvice).reportActiveTasks().asLong == 0
        }
        consumer.errors.isEmpty()
    }

    void "a consumer whose channel fails stops once the listener is done"() {
        given:
        applicationContext.close()
        startContext("micronaut.executors.consumer.type": "fixed", "micronaut.executors.consumer.n-threads": 1,
                "rabbitmq.topology-recovery-enabled": false)
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)
        RabbitMQConsumerAdvice advice = applicationContext.getBean(RabbitMQConsumerAdvice)
        publish("async-deleted", "abc")
        waitFor {
            assert consumer.channel != null
        }

        when: "the broker closes the channel, for a message it does not know"
        consumer.channel.basicAck(1000, false)

        then:
        waitFor {
            assert !consumer.channel.isOpen()
        }
        advice.reportActiveTasks().asLong == 1

        when:
        consumer.done.complete(null)

        then:
        waitFor {
            assert advice.reportActiveTasks().asLong == 0
        }
    }

    void "messages that the broker acknowledged are handled even if the consumer stops"() {
        given:
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)
        publish("async-auto", "first")
        publish("async-auto", "second")
        waitFor {
            assert consumer.received == ["first"]
            assert applicationContext.getBean(RabbitMQConsumerAdvice).reportActiveTasks().asLong == 2
        }

        when:
        CompletionStage<?> stopped = applicationContext.getBean(RabbitMQConsumerAdvice).shutdownGracefully()
        consumer.done.complete(null)
        stopped.toCompletableFuture().get(10, TimeUnit.SECONDS)

        then:
        consumer.received == ["first", "second"]
    }

    void "a message that waits is left to another consumer when the consumer stops"() {
        given:
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)
        publish("async-order", "first")
        publish("async-order", "second")
        waitFor {
            assert consumer.received == ["first"]
            assert applicationContext.getBean(RabbitMQConsumerAdvice).reportActiveTasks().asLong == 2
        }

        when:
        CompletionStage<?> stopped = applicationContext.getBean(RabbitMQConsumerAdvice).shutdownGracefully()
        consumer.done.complete(null)
        stopped.toCompletableFuture().get(10, TimeUnit.SECONDS)

        then:
        consumer.received == ["first"]
        waitFor {
            assert channel.messageCount("async-order") == 1
        }
    }

    void "the reply is what the future completes with"() {
        when:
        publish("async-reply", "abc")
        GetResponse answer = null
        waitFor {
            answer = answer ?: channel.basicGet("async-answers", true)
            assert answer != null
        }

        then:
        new String(answer.body) == "ABC"
    }

    void "the reply is what a future with a type variable of its own completes with"() {
        when:
        publish("async-tagged", "abc")
        GetResponse answer = null
        waitFor {
            answer = answer ?: channel.basicGet("async-answers", true)
            assert answer != null
        }

        then:
        new String(answer.body) == "ABC"
    }

    void "a listener can wait for the reply of another one"() {
        when:
        publish("async-rpc", "abc")
        GetResponse answer = null
        waitFor {
            answer = answer ?: channel.basicGet("async-answers", true)
            assert answer != null
        }

        then:
        new String(answer.body) == "ABC!"
    }

    void "a listener whose future has no value does not reply"() {
        given:
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)

        when:
        publish(queue, queue)

        then:
        waitFor {
            assert consumer.withoutReply.contains(queue)
            assert applicationContext.getBean(RabbitMQConsumerAdvice).reportActiveTasks().asLong == 0
        }
        channel.messageCount("async-answers") == 0

        where:
        queue << ["async-void", "async-void-subtype", "async-void-class"]
    }

    void "a future that fails rejects the message and is handled as an exception of the listener"() {
        given:
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)

        when:
        publish("async-failure", "abc")

        then:
        waitFor {
            assert consumer.errors.size() == 1
            assert consumer.errors[0].cause instanceof IllegalStateException
            assert consumer.errors[0].cause.message == "boom abc"
            assert channel.messageCount("async-dead") == 1
        }
    }

    void "a message that the executor of the listener refuses is delivered again and not counted as being handled"() {
        given:
        AsyncConsumer consumer = applicationContext.getBean(AsyncConsumer)

        when:
        publish("async-refused", "abc")

        then:
        recovery.eventually {
            assert consumer.received == ["abc"]
        }

        when:
        consumer.done.complete(null)

        then:
        waitFor {
            assert applicationContext.getBean(RabbitMQConsumerAdvice).reportActiveTasks().asLong == 0
        }
        RefusingExecutor.refused == 1
    }

    /** The type variable is not what the future completes with. */
    static class TaggedFuture<T> extends CompletableFuture<String> {
    }

    /** The type variable is what the future completes with, whatever it is called. */
    static class Reply<R> extends CompletableFuture<R> {
    }

    /** What the future completes with is said by the class that this one extends. */
    static class Ack extends Reply<Void> {
    }

    static class NamedAck extends Ack {
    }

    private void publish(String queue, String text) {
        channel.basicPublish("", queue, new AMQP.BasicProperties.Builder().contentType("text/plain").replyTo("async-answers").build(), text.bytes)
    }

    @Requires(property = "spec.name", value = "AsyncListenerSpec")
    @RabbitClient
    @RabbitProperty(name = "replyTo", value = "amq.rabbitmq.reply-to")
    static interface MyClient {

        @Binding("async-reply")
        CompletableFuture<String> upperCase(String data)
    }

    /** Refuses the first task, as a bounded executor with too much to do does. */
    @Requires(property = "spec.name", value = "AsyncListenerSpec")
    @Singleton
    @Named("refusing")
    static class RefusingExecutor extends ThreadPoolExecutor {

        // static, as the metrics put an executor of their own around the bean
        static volatile int refused

        RefusingExecutor() {
            super(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<Runnable>())
            refused = 0
        }

        @Override
        void execute(Runnable command) {
            if (refused == 0) {
                refused = 1
                throw new RejectedExecutionException("too much to do")
            }
            super.execute(command)
        }
    }

    @Requires(property = "spec.name", value = "AsyncListenerSpec")
    @RabbitListener
    static class AsyncConsumer implements RabbitListenerExceptionHandler {

        List<String> received = new CopyOnWriteArrayList<>()
        List<String> withoutReply = new CopyOnWriteArrayList<>()
        List<RabbitListenerException> errors = new CopyOnWriteArrayList<>()
        CompletableFuture<Void> done = new CompletableFuture<>()
        volatile Channel channel
        private final MyClient client

        AsyncConsumer(MyClient client) {
            this.client = client
        }

        @Queue(value = "async-auto", autoAcknowledgment = true)
        CompletionStage<Void> listenAcknowledged(String data) {
            received.add(data)
            return done
        }

        @Queue("async-deleted")
        CompletionStage<Void> listen(String data, Channel channel) {
            this.channel = channel
            received.add(data)
            return done
        }

        @Queue("async-rpc")
        CompletionStage<String> rpc(String data) {
            return client.upperCase(data).thenApply { it + "!" }
        }

        @Queue("async-order")
        CompletionStage<Void> listen(String data) {
            received.add(data)
            return done
        }

        @RabbitConnection(executor = "refusing")
        @Queue("async-refused")
        CompletionStage<Void> listenRefused(String data) {
            received.add(data)
            return done
        }

        @Queue("async-reply")
        CompletableFuture<String> reply(String data) {
            return CompletableFuture.supplyAsync { data.toUpperCase() }
        }

        @Queue("async-tagged")
        TaggedFuture<Void> tagged(String data) {
            TaggedFuture<Void> future = new TaggedFuture<>()
            future.complete(data.toUpperCase())
            return future
        }

        @Queue("async-void")
        CompletionStage<Void> withoutReply(String data) {
            return CompletableFuture.runAsync { withoutReply.add(data) }
        }

        @Queue("async-void-subtype")
        Reply<Void> withoutReplyOfSubtype(String data) {
            withoutReply.add(data)
            Reply<Void> reply = new Reply<>()
            reply.complete(null)
            return reply
        }

        @Queue("async-void-class")
        NamedAck withoutReplyOfClass(String data) {
            withoutReply.add(data)
            NamedAck ack = new NamedAck()
            ack.complete(null)
            return ack
        }

        @Queue("async-failure")
        CompletionStage<Void> fail(String data) {
            return CompletableFuture.runAsync { throw new IllegalStateException("boom " + data) }
        }

        @Override
        void handle(RabbitListenerException exception) {
            errors.add(exception)
        }
    }
}
