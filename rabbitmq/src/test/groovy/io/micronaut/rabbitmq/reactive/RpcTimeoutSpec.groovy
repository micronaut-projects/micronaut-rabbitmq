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
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class RpcTimeoutSpec extends Specification {

    void "test RPC call times out when no reply arrives"() {
        given: "a channel that never delivers a reply"
        Channel channel = Mock()
        ChannelPool pool = Mock() {
            getChannel() >> channel
        }
        SingleRabbitConnectionFactoryConfig config = new SingleRabbitConnectionFactoryConfig()
        config.rpc.timeout = Duration.ofMillis(100)
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(pool, config)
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
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(pool, config)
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
        ReactorReactivePublisher publisher = new ReactorReactivePublisher(pool, config)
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
