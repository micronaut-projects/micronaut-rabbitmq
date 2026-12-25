package io.micronaut.rabbitmq.listener

import com.rabbitmq.client.AMQP
import com.rabbitmq.client.Channel
import com.rabbitmq.client.Connection
import com.rabbitmq.client.ConnectionFactory
import com.rabbitmq.client.GetResponse
import com.rabbitmq.client.RecoverableChannel
import io.micronaut.context.annotation.Requires
import io.micronaut.context.event.BeanCreatedEvent
import io.micronaut.context.event.BeanCreatedEventListener
import io.micronaut.core.type.Argument
import io.micronaut.rabbitmq.AbstractRabbitMQTest
import io.micronaut.rabbitmq.annotation.Queue
import io.micronaut.rabbitmq.annotation.RabbitConnection
import io.micronaut.rabbitmq.annotation.RabbitListener
import io.micronaut.rabbitmq.bind.RabbitConsumerState
import io.micronaut.rabbitmq.connect.ChannelPool
import io.micronaut.rabbitmq.intercept.MutableBasicProperties
import io.micronaut.rabbitmq.serdes.RabbitMessageSerDes
import jakarta.inject.Singleton

import java.lang.reflect.InvocationHandler
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class AsyncReplySpec extends AbstractRabbitMQTest {

    private static final List<String> QUEUES = ["async-together", "async-orders", "async-batch", "async-together-answers"]

    Connection connection
    Channel channel

    void setup() {
        connection = new ConnectionFactory(host: rabbitContainer.host, port: rabbitContainer.getMappedPort(5672)).newConnection()
        channel = connection.createChannel()
        QUEUES.each {
            channel.queueDelete(it)
            channel.queueDeclare(it, false, false, false, [:])
        }
        startContext("micronaut.executors.single.type": "fixed", "micronaut.executors.single.n-threads": 1)
    }

    void cleanup() {
        if (applicationContext?.isRunning()) {
            // the context waits for a listener that is not done, also when a condition above has failed
            applicationContext.findBean(Replies).ifPresent { it.done.complete("done") }
        }
        applicationContext?.close()
        QUEUES.each { channel.queueDelete(it) }
        connection?.close()
    }

    void "replies to messages whose futures complete together are published one by one"() {
        given:
        Replies replies = applicationContext.getBean(Replies)
        WatchedPool pool = applicationContext.getBean(WatchedPool)

        when:
        5.times { publish("async-together", "message " + it) }

        then: "one thread is enough for all of them, as the listener is asynchronous"
        waitFor {
            assert replies.received.size() == 5
        }

        when:
        replies.done.complete("done")

        then:
        waitFor {
            assert channel.messageCount("async-together-answers") == 5
        }
        pool.mostAtOnce.get() == 1
    }

    void "the serializer of a reply is told the type arguments of what the future completes with"() {
        when:
        publish("async-orders", "abc")
        GetResponse answer = null
        waitFor {
            answer = answer ?: channel.basicGet("async-together-answers", true)
            assert answer != null
        }

        then:
        new String(answer.body) == "orders: abc-1, abc-2"
    }

    void "the serializer of a reply is told of an array of what a type variable stands for"() {
        when:
        publish("async-batch", "abc")
        GetResponse answer = null
        waitFor {
            answer = answer ?: channel.basicGet("async-together-answers", true)
            assert answer != null
        }

        then:
        new String(answer.body) == "batch: abc-1, abc-2"
    }

    private void publish(String queue, String text) {
        channel.basicPublish("", queue, new AMQP.BasicProperties.Builder().contentType("text/plain").replyTo("async-together-answers").build(), text.bytes)
    }

    static class Order {
        String name
    }

    static class Orders extends CompletableFuture<List<Order>> {
    }

    static class Batch<T> extends CompletableFuture<List<T[]>> {
    }

    @Requires(property = "spec.name", value = "AsyncReplySpec")
    @RabbitListener
    static class Replies {

        List<String> received = new CopyOnWriteArrayList<>()
        CompletableFuture<String> done = new CompletableFuture<>()

        @RabbitConnection(executor = "single")
        @Queue(value = "async-together", prefetch = 5)
        CompletableFuture<String> together(String data) {
            received.add(data)
            return done.thenApplyAsync { it }
        }

        @Queue("async-orders")
        Orders orders(String data) {
            Orders orders = new Orders()
            orders.complete([new Order(name: data + "-1"), new Order(name: data + "-2")])
            return orders
        }

        @Queue("async-batch")
        Batch<Order> batch(String data) {
            Batch<Order> batch = new Batch<>()
            batch.complete([[new Order(name: data + "-1"), new Order(name: data + "-2")] as Order[]])
            return batch
        }
    }

    @Requires(property = "spec.name", value = "AsyncReplySpec")
    @Singleton
    static class BatchSerDes implements RabbitMessageSerDes<List<Order[]>> {

        @Override
        List<Order[]> deserialize(RabbitConsumerState consumerState, Argument<List<Order[]>> argument) {
            throw new UnsupportedOperationException()
        }

        @Override
        byte[] serialize(List<Order[]> data, MutableBasicProperties properties) {
            return ("batch: " + data*.toList().flatten()*.name.join(", ")).bytes
        }

        @Override
        boolean supports(Argument<List<Order[]>> type) {
            return type.type == List && type.firstTypeVariable.map { it.type == Order[] }.orElse(false)
        }

        @Override
        int getOrder() {
            return HIGHEST_PRECEDENCE
        }
    }

    @Requires(property = "spec.name", value = "AsyncReplySpec")
    @Singleton
    static class OrdersSerDes implements RabbitMessageSerDes<List<Order>> {

        @Override
        List<Order> deserialize(RabbitConsumerState consumerState, Argument<List<Order>> argument) {
            throw new UnsupportedOperationException()
        }

        @Override
        byte[] serialize(List<Order> data, MutableBasicProperties properties) {
            return ("orders: " + data*.name.join(", ")).bytes
        }

        @Override
        boolean supports(Argument<List<Order>> type) {
            return type.type == List && type.firstTypeVariable.map { it.type == Order }.orElse(false)
        }

        @Override
        int getOrder() {
            return HIGHEST_PRECEDENCE
        }
    }

    /** Counts the threads that publish on a channel at the same time. */
    @Requires(property = "spec.name", value = "AsyncReplySpec")
    @Singleton
    static class WatchedPool implements BeanCreatedEventListener<ChannelPool> {

        final AtomicInteger mostAtOnce = new AtomicInteger()

        @Override
        ChannelPool onCreated(BeanCreatedEvent<ChannelPool> event) {
            ChannelPool pool = event.bean
            return proxy(ChannelPool, pool) { Method method, Object result ->
                result instanceof Channel && !Proxy.isProxyClass(result.getClass()) ? watched(result) : result
            } as ChannelPool
        }

        private Channel watched(Channel channel) {
            AtomicInteger publishing = new AtomicInteger()
            return Proxy.newProxyInstance(getClass().classLoader, [RecoverableChannel] as Class[], { Object self, Method method, Object[] arguments ->
                if (method.name != "basicPublish") {
                    return forward(method, channel, arguments)
                }
                int now = publishing.incrementAndGet()
                mostAtOnce.accumulateAndGet(now, Math::max)
                try {
                    sleep(100)
                    return forward(method, channel, arguments)
                } finally {
                    publishing.decrementAndGet()
                }
            } as InvocationHandler) as Channel
        }

        private static Object proxy(Class<?> type, Object target, Closure<Object> result) {
            return Proxy.newProxyInstance(type.classLoader, [type] as Class[], { Object self, Method method, Object[] arguments ->
                result.call(method, forward(method, target, arguments))
            } as InvocationHandler)
        }

        private static Object forward(Method method, Object target, Object[] arguments) {
            try {
                return method.invoke(target, arguments)
            } catch (InvocationTargetException e) {
                throw e.targetException
            }
        }
    }
}
