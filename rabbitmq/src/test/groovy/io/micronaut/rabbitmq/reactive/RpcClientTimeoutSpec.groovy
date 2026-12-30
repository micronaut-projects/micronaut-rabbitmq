package io.micronaut.rabbitmq.reactive

import com.rabbitmq.client.Channel
import com.rabbitmq.client.Connection
import io.micronaut.context.annotation.EachBean
import io.micronaut.context.annotation.Parameter
import io.micronaut.context.annotation.Replaces
import io.micronaut.context.annotation.Requires
import io.micronaut.rabbitmq.AbstractRabbitMQTest
import io.micronaut.rabbitmq.annotation.Binding
import io.micronaut.rabbitmq.annotation.RabbitClient
import io.micronaut.rabbitmq.annotation.RabbitProperty
import io.micronaut.rabbitmq.connect.DefaultChannelPool
import io.micronaut.rabbitmq.connect.RabbitConnectionFactoryConfig
import org.reactivestreams.Publisher
import reactor.core.publisher.Mono

import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

class RpcClientTimeoutSpec extends AbstractRabbitMQTest {

    void "test RPC timeout reaches a #type client with one IO thread while basicCancel waits for the broker"() {
        given: "one IO thread, no reply, and a basicCancel that waits until the broker answers"
        startContext(["rabbitmq.rpc.timeout": "100ms",
                      "micronaut.executors.io.type": "fixed",
                      "micronaut.executors.io.number-of-threads": 1])
        HeldCancelChannelPool pool = applicationContext.getBean(HeldCancelChannelPool)
        TimeoutClient client = applicationContext.getBean(TimeoutClient)
        // the channel pool initializers get and return a channel on startup
        int returnedOnStartup = pool.returned.get()

        when: "the RPC timeout fires"
        rpc(client).get(5, TimeUnit.SECONDS)

        then: "the client gets the timeout while basicCancel still waits"
        ExecutionException e = thrown()
        e.cause instanceof TimeoutException
        pool.cancelling.await(10, TimeUnit.SECONDS)
        pool.returned.get() == returnedOnStartup

        when: "the broker answers"
        pool.brokerAnswers.countDown()

        then: "the channel goes back to the pool once"
        waitFor {
            assert pool.returned.get() == returnedOnStartup + 1
        }

        cleanup:
        pool?.brokerAnswers?.countDown()

        where:
        type       | rpc
        "reactive" | { Mono.from(it.reactive("hello")).toFuture() }
        "async"    | { it.async("hello") }
    }

    @Requires(property = "spec.name", value = "RpcClientTimeoutSpec")
    @RabbitClient
    @RabbitProperty(name = "replyTo", value = "amq.rabbitmq.reply-to")
    static interface TimeoutClient {

        // no queue is bound to this routing key, so no reply arrives
        @Binding("rpc-no-reply")
        Publisher<String> reactive(String data)

        @Binding("rpc-no-reply")
        CompletableFuture<String> async(String data)
    }

    @Requires(property = "spec.name", value = "RpcClientTimeoutSpec")
    @Replaces(DefaultChannelPool)
    @EachBean(Connection)
    static class HeldCancelChannelPool extends DefaultChannelPool {

        CountDownLatch cancelling = new CountDownLatch(1)
        CountDownLatch brokerAnswers = new CountDownLatch(1)
        AtomicInteger returned = new AtomicInteger()

        HeldCancelChannelPool(@Parameter String name,
                              @Parameter Connection connection,
                              @Parameter RabbitConnectionFactoryConfig config) {
            super(name, connection, config)
        }

        @Override
        protected Channel createChannel() throws IOException {
            new HeldCancelChannel(channel: super.createChannel(), pool: this)
        }

        @Override
        void returnChannel(Channel channel) {
            returned.incrementAndGet()
            super.returnChannel(channel)
        }
    }

    static class HeldCancelChannel implements Channel {

        @Delegate
        Channel channel
        HeldCancelChannelPool pool

        @Override
        void basicCancel(String consumerTag) throws IOException {
            pool.cancelling.countDown()
            assert pool.brokerAnswers.await(10, TimeUnit.SECONDS)
            channel.basicCancel(consumerTag)
        }
    }
}
