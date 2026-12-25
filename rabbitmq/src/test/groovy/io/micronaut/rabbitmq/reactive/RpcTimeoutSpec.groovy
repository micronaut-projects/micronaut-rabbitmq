package io.micronaut.rabbitmq.reactive

import com.rabbitmq.client.AMQP
import com.rabbitmq.client.AlreadyClosedException
import com.rabbitmq.client.Channel
import com.rabbitmq.client.ShutdownSignalException
import io.micronaut.rabbitmq.connect.ChannelPool
import io.micronaut.rabbitmq.connect.SingleRabbitConnectionFactoryConfig
import reactor.core.Exceptions
import spock.lang.Specification

import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class RpcTimeoutSpec extends Specification {

    // runs the cleanup on the thread that triggers it, so it is done when the call fails
    Executor sameThread = { Runnable task -> task.run() } as Executor

    void "test RPC call times out when no reply arrives"() {
        given: "a channel that never delivers a reply"
        Channel channel = Mock()
        ChannelPool pool = Mock() {
            getChannel() >> channel
        }
        SingleRabbitConnectionFactoryConfig config = new SingleRabbitConnectionFactoryConfig()
        config.rpc.timeout = Duration.ofMillis(100)
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(pool, config, sameThread)
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .replyTo("amq.rabbitmq.reply-to")
                .build()
        RabbitPublishState publishState = new RabbitPublishState("", "rpc", false, properties, "hello".bytes)

        when: "the caller waits longer than the RPC timeout"
        publisher.publishAndReply(publishState).blockFirst(Duration.ofSeconds(5))

        then: "the RPC timeout fires first and cancels the reply consumer"
        RuntimeException e = thrown()
        // blockFirst's own timeout also has a TimeoutException cause; unwrap only strips Reactor's wrapper
        Exceptions.unwrap(e) instanceof TimeoutException
        1 * channel.basicConsume("amq.rabbitmq.reply-to", true, _) >> "amq.ctag-reply"
        1 * channel.basicCancel("amq.ctag-reply")

        then: "and only then the channel goes back to the pool"
        1 * pool.returnChannel(channel)
    }

    void "test RPC call times out when the channel is already closed"() {
        given: "a channel that closes before a reply arrives"
        Channel channel = Mock()
        ChannelPool pool = Mock() {
            getChannel() >> channel
        }
        SingleRabbitConnectionFactoryConfig config = new SingleRabbitConnectionFactoryConfig()
        config.rpc.timeout = Duration.ofMillis(100)
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(pool, config, sameThread)
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .replyTo("amq.rabbitmq.reply-to")
                .build()
        RabbitPublishState publishState = new RabbitPublishState("", "rpc", false, properties, "hello".bytes)

        when: "the RPC timeout fires before the reply consumer is told that the channel closed"
        publisher.publishAndReply(publishState).blockFirst(Duration.ofSeconds(5))

        then: "the caller still gets the timeout and the channel goes back to the pool"
        RuntimeException e = thrown()
        Exceptions.unwrap(e) instanceof TimeoutException
        1 * channel.basicConsume("amq.rabbitmq.reply-to", true, _) >> "amq.ctag-reply"
        1 * channel.basicCancel("amq.ctag-reply") >> { throw new AlreadyClosedException(new ShutdownSignalException(false, false, null, channel)) }
        1 * pool.returnChannel(channel)
    }

    void "test RPC timeout reaches the caller while basicCancel waits for the broker"() {
        given: "a basicCancel that waits until the broker answers"
        List<String> events = Collections.synchronizedList([])
        CountDownLatch cancelling = new CountDownLatch(1)
        CountDownLatch brokerAnswers = new CountDownLatch(1)
        CountDownLatch returned = new CountDownLatch(1)
        Channel channel = Mock() {
            basicConsume("amq.rabbitmq.reply-to", true, _) >> "amq.ctag-reply"
            basicCancel("amq.ctag-reply") >> {
                cancelling.countDown()
                assert brokerAnswers.await(10, TimeUnit.SECONDS)
                events << "basicCancel"
            }
        }
        ChannelPool pool = Mock() {
            getChannel() >> channel
            returnChannel(channel) >> {
                events << "returnChannel"
                returned.countDown()
            }
        }
        ExecutorService executor = Executors.newSingleThreadExecutor()
        SingleRabbitConnectionFactoryConfig config = new SingleRabbitConnectionFactoryConfig()
        config.rpc.timeout = Duration.ofMillis(100)
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(pool, config, executor)
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .replyTo("amq.rabbitmq.reply-to")
                .build()
        RabbitPublishState publishState = new RabbitPublishState("", "rpc", false, properties, "hello".bytes)

        when: "the RPC timeout fires"
        publisher.publishAndReply(publishState).blockFirst(Duration.ofSeconds(5))

        then: "the caller gets the timeout while basicCancel still waits"
        RuntimeException e = thrown()
        Exceptions.unwrap(e) instanceof TimeoutException
        cancelling.await(10, TimeUnit.SECONDS)
        events.isEmpty()

        when: "the broker answers"
        brokerAnswers.countDown()

        then: "the channel goes back to the pool only after basicCancel"
        returned.await(10, TimeUnit.SECONDS)
        events == ["basicCancel", "returnChannel"]

        cleanup:
        executor.shutdown()
    }

    void "test RPC call times out when the executor is shut down"() {
        given: "an executor that rejects the cleanup, as while the application stops"
        Channel channel = Mock()
        ChannelPool pool = Mock() {
            getChannel() >> channel
        }
        ExecutorService executor = Executors.newSingleThreadExecutor()
        executor.shutdown()
        SingleRabbitConnectionFactoryConfig config = new SingleRabbitConnectionFactoryConfig()
        config.rpc.timeout = Duration.ofMillis(100)
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(pool, config, executor)
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .replyTo("amq.rabbitmq.reply-to")
                .build()
        RabbitPublishState publishState = new RabbitPublishState("", "rpc", false, properties, "hello".bytes)

        when: "the RPC timeout fires"
        publisher.publishAndReply(publishState).blockFirst(Duration.ofSeconds(5))

        then: "the caller still gets the timeout and the reply consumer is cancelled"
        RuntimeException e = thrown()
        Exceptions.unwrap(e) instanceof TimeoutException
        1 * channel.basicConsume("amq.rabbitmq.reply-to", true, _) >> "amq.ctag-reply"
        1 * channel.basicCancel("amq.ctag-reply")

        then: "and only then the channel goes back to the pool"
        1 * pool.returnChannel(channel)
    }

    void "test channel acquired after the RPC timeout goes back to the pool"() {
        given: "a pool that hands out the channel only after the RPC timeout fired"
        Channel channel = Mock()
        CountDownLatch timedOut = new CountDownLatch(1)
        ChannelPool pool = Mock() {
            getChannel() >> {
                assert timedOut.await(5, TimeUnit.SECONDS)
                channel
            }
        }
        SingleRabbitConnectionFactoryConfig config = new SingleRabbitConnectionFactoryConfig()
        config.rpc.timeout = Duration.ofMillis(100)
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(pool, config, sameThread)
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .replyTo("amq.rabbitmq.reply-to")
                .build()
        RabbitPublishState publishState = new RabbitPublishState("", "rpc", false, properties, "hello".bytes)

        when: "the channel arrives after the RPC timeout cancelled the call"
        publisher.publishAndReply(publishState)
                .doOnError(TimeoutException) { timedOut.countDown() }
                .blockFirst(Duration.ofSeconds(5))

        then: "the call fails and the channel goes back to the pool once"
        RuntimeException e = thrown()
        Exceptions.unwrap(e) instanceof TimeoutException
        1 * pool.returnChannel(channel)
    }
}
