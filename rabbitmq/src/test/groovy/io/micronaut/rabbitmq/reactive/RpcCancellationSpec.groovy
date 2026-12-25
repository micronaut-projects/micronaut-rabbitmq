package io.micronaut.rabbitmq.reactive

import com.rabbitmq.client.AMQP
import com.rabbitmq.client.Channel
import com.rabbitmq.client.Consumer
import com.rabbitmq.client.Envelope
import io.micronaut.rabbitmq.bind.RabbitConsumerState
import io.micronaut.rabbitmq.connect.ChannelPool
import io.micronaut.rabbitmq.connect.SingleRabbitConnectionFactoryConfig
import reactor.core.publisher.BaseSubscriber
import spock.lang.Specification

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class RpcCancellationSpec extends Specification {

    List<String> events = Collections.synchronizedList([])
    Channel channel = Mock()
    ChannelPool pool = Mock()
    // runs the cleanup on the thread that triggers it, so it is done once that test thread ends
    Executor sameThread = { Runnable task -> task.run() } as Executor
    ReactorReactivePublisher publisher = new ReactorReactivePublisher(pool, new SingleRabbitConnectionFactoryConfig(), sameThread)
    BaseSubscriber<RabbitConsumerState> subscriber = new BaseSubscriber<RabbitConsumerState>() {}

    void setup() {
        pool.returnChannel(channel) >> { events << "returnChannel" }
    }

    void "test cancelling while basicConsume waits for the broker returns the channel without publishing"() {
        given: "a basicConsume that blocks until the broker answers"
        CountDownLatch consuming = new CountDownLatch(1)
        CountDownLatch brokerAnswers = new CountDownLatch(1)
        channel.basicConsume("amq.rabbitmq.reply-to", true, _) >> {
            consuming.countDown()
            assert brokerAnswers.await(10, TimeUnit.SECONDS)
            events << "basicConsume returned"
            "amq.ctag-reply"
        }
        channel.basicPublish(*_) >> { events << "basicPublish" }
        channel.basicCancel("amq.ctag-reply") >> { events << "basicCancel" }

        when: "the subscriber cancels, as the RPC timeout does, while basicConsume waits"
        Thread setupThread = Thread.start { publisher.publishRpcInternal(channel, rpcPublishState()).subscribe(subscriber) }
        assert consuming.await(10, TimeUnit.SECONDS)
        subscriber.cancel()

        then: "the channel is not returned while the setup still uses it"
        events.isEmpty()

        when: "the broker answers"
        brokerAnswers.countDown()
        setupThread.join(10000)

        then: "the request is not sent, the reply consumer is cancelled, and only then the channel goes back to the pool"
        events == ["basicConsume returned", "basicCancel", "returnChannel"]
    }

    void "test a #second while the #first is inside basicCancel returns the channel only after basicCancel"() {
        given: "a basicCancel that is paused until the test lets it finish"
        CountDownLatch cancelling = new CountDownLatch(1)
        CountDownLatch cancelFinishes = new CountDownLatch(1)
        AtomicReference<Consumer> replyConsumer = new AtomicReference<>()
        channel.basicConsume("amq.rabbitmq.reply-to", true, _) >> { args ->
            replyConsumer.set(args[2] as Consumer)
            "amq.ctag-reply"
        }
        channel.basicCancel("amq.ctag-reply") >> {
            events << "basicCancel started"
            cancelling.countDown()
            assert cancelFinishes.await(10, TimeUnit.SECONDS)
            events << "basicCancel finished"
        }
        Map<String, Closure> actions = [
                reply : { replyConsumer.get().handleDelivery("amq.ctag-reply", new Envelope(1L, false, "", ""), new AMQP.BasicProperties(), "reply".bytes) },
                cancel: { subscriber.cancel() }
        ]
        publisher.publishRpcInternal(channel, rpcPublishState()).subscribe(subscriber)

        when: "the second one comes while the first one is paused inside basicCancel"
        Thread firstThread = Thread.start(actions[first])
        assert cancelling.await(10, TimeUnit.SECONDS)
        Thread secondThread = Thread.start(actions[second])
        waitUntilBlockedOrFinished(secondThread)

        then: "the channel is not returned while basicCancel runs"
        events == ["basicCancel started"]

        when: "basicCancel finishes"
        cancelFinishes.countDown()
        [firstThread, secondThread]*.join(10000)

        then: "the channel goes back to the pool only after that"
        events == ["basicCancel started", "basicCancel finished", "returnChannel"]

        where:
        first    | second
        "reply"  | "cancel"
        "cancel" | "reply"
    }

    private static RabbitPublishState rpcPublishState() {
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .replyTo("amq.rabbitmq.reply-to")
                .build()
        new RabbitPublishState("", "rpc", false, properties, "hello".bytes)
    }

    // waits until the thread is parked on a lock or latch or has ended, so the check after it needs no fixed sleep
    private static void waitUntilBlockedOrFinished(Thread thread) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while ((thread.state == Thread.State.NEW || thread.state == Thread.State.RUNNABLE) && System.nanoTime() < deadline) {
            Thread.sleep(5)
        }
    }
}
