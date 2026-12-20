package io.micronaut.rabbitmq.reactive

import com.rabbitmq.client.AMQP
import com.rabbitmq.client.Channel
import com.rabbitmq.client.Consumer
import com.rabbitmq.client.Envelope
import io.micronaut.rabbitmq.bind.RabbitConsumerState
import io.micronaut.rabbitmq.connect.ChannelPool
import io.micronaut.rabbitmq.connect.RabbitConnectionFactoryConfig
import org.reactivestreams.Subscription
import reactor.core.publisher.BaseSubscriber
import spock.lang.Specification

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class RpcCancellationSpec extends Specification {

    void "test the reply consumer is cancelled before the channel returns to the pool"() {
        given: "an RPC publish on a channel drawn from the pool"
        String consumerTag = "amq.ctag-reply-to"
        Channel channel = Mock(Channel)
        ChannelPool channelPool = Mock(ChannelPool)
        RabbitConnectionFactoryConfig config = Mock(RabbitConnectionFactoryConfig)
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(channelPool, config)

        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .replyTo("amq.rabbitmq.reply-to")
                .build()
        RabbitPublishState publishState = new RabbitPublishState(
                "", "no.consumer.bound.here", false, properties, "hi".bytes)

        when: "the subscriber cancels before a reply arrives, as a timeout would"
        def subscription = publisher.publishRpcInternal(channel, publishState).subscribe()
        subscription.dispose()

        then: "the reply consumer was attached and the message published"
        1 * channel.basicConsume("amq.rabbitmq.reply-to", true, _) >> consumerTag
        1 * channel.basicPublish(_, _, _, _, _)

        then: "the reply consumer is cancelled"
        1 * channel.basicCancel(consumerTag)

        then: "and only then is the channel handed back, so it cannot be drawn while still consuming"
        1 * channelPool.returnChannel(channel)
    }

    void "test cancelling while basicConsume waits for the broker keeps the channel checked out until setup stops"() {
        given: "a basicConsume that blocks until the test lets the broker answer"
        String consumerTag = "amq.ctag-reply-to"
        CountDownLatch consuming = new CountDownLatch(1)
        CountDownLatch brokerAnswers = new CountDownLatch(1)
        List<String> events = Collections.synchronizedList([])
        Channel channel = Mock(Channel)
        ChannelPool channelPool = Mock(ChannelPool)
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(channelPool, Mock(RabbitConnectionFactoryConfig))
        RabbitPublishState publishState = rpcPublishState()

        channel.basicConsume("amq.rabbitmq.reply-to", true, _) >> {
            consuming.countDown()
            assert brokerAnswers.await(10, TimeUnit.SECONDS)
            events << "basicConsume returned"
            return consumerTag
        }
        channel.basicPublish(_, _, _, _, _) >> { events << "basicPublish" }
        channel.basicCancel(consumerTag) >> { events << "basicCancel" }
        channelPool.returnChannel(channel) >> { events << "returnChannel" }

        AtomicReference<Subscription> subscription = new AtomicReference<>()
        def subscriber = new BaseSubscriber<RabbitConsumerState>() {
            @Override
            protected void hookOnSubscribe(Subscription s) {
                subscription.set(s)
                s.request(Long.MAX_VALUE)
            }
        }

        when: "the subscriber cancels, as a timeout would, while basicConsume is waiting for the broker"
        Thread setup = Thread.start {
            publisher.publishRpcInternal(channel, publishState).subscribe(subscriber)
        }
        assert consuming.await(10, TimeUnit.SECONDS)
        subscription.get().cancel()

        then: "the channel is not returned while setup is still running"
        events.isEmpty()

        when: "the broker answers and setup resumes"
        brokerAnswers.countDown()
        setup.join(10000)

        then: "setup stops without publishing, removes the consumer it just registered, and only then returns the channel"
        !setup.alive
        events == ["basicConsume returned", "basicCancel", "returnChannel"]
    }

    void "test cancelling while the reply callback is inside basicCancel does not return the channel before it finishes"() {
        given: "a reply callback that will be paused inside basicCancel"
        String consumerTag = "amq.ctag-reply-to"
        CountDownLatch cancelling = new CountDownLatch(1)
        CountDownLatch cancelCompletes = new CountDownLatch(1)
        List<String> events = Collections.synchronizedList([])
        Channel channel = Mock(Channel)
        ChannelPool channelPool = Mock(ChannelPool)
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(channelPool, Mock(RabbitConnectionFactoryConfig))
        RabbitPublishState publishState = rpcPublishState()

        AtomicReference<Consumer> replyConsumer = new AtomicReference<>()
        channel.basicConsume("amq.rabbitmq.reply-to", true, _) >> { args ->
            replyConsumer.set(args[2] as Consumer)
            return consumerTag
        }
        channel.basicCancel(consumerTag) >> {
            events << "basicCancel started"
            cancelling.countDown()
            assert cancelCompletes.await(10, TimeUnit.SECONDS)
            events << "basicCancel finished"
        }
        channelPool.returnChannel(channel) >> { events << "returnChannel" }

        AtomicReference<Subscription> subscription = new AtomicReference<>()
        def subscriber = new BaseSubscriber<RabbitConsumerState>() {
            @Override
            protected void hookOnSubscribe(Subscription s) {
                subscription.set(s)
                s.request(Long.MAX_VALUE)
            }
        }

        when: "a reply arrives and its callback is paused inside basicCancel"
        publisher.publishRpcInternal(channel, publishState).subscribe(subscriber)
        Thread delivery = Thread.start {
            replyConsumer.get().handleDelivery(consumerTag, new Envelope(1L, false, "", ""),
                    new AMQP.BasicProperties(), "reply".bytes)
        }
        assert cancelling.await(10, TimeUnit.SECONDS)

        and: "the subscriber cancels while that is still going on"
        Thread canceller = Thread.start { subscription.get().cancel() }
        waitUntilBlockedOrFinished(canceller)

        then: "the channel is not returned while the consumer is still being cancelled"
        events == ["basicCancel started"]

        when: "basicCancel completes"
        cancelCompletes.countDown()
        delivery.join(10000)
        canceller.join(10000)

        then: "the channel is returned only after that"
        !delivery.alive
        !canceller.alive
        events == ["basicCancel started", "basicCancel finished", "returnChannel"]
    }

    private static RabbitPublishState rpcPublishState() {
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .replyTo("amq.rabbitmq.reply-to")
                .build()
        return new RabbitPublishState("", "no.consumer.bound.here", false, properties, "hi".bytes)
    }

    /**
     * Waits until the thread is parked on something (a latch, a lock) or has ended, so the check
     * that follows does not depend on a fixed sleep.
     */
    private static void waitUntilBlockedOrFinished(Thread thread) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while ((thread.state == Thread.State.NEW || thread.state == Thread.State.RUNNABLE)
                && System.nanoTime() < deadline) {
            Thread.sleep(5)
        }
    }
}
