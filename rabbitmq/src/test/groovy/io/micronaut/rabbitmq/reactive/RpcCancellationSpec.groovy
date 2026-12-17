package io.micronaut.rabbitmq.reactive

import com.rabbitmq.client.AMQP
import com.rabbitmq.client.Channel
import com.rabbitmq.client.Consumer
import io.micronaut.rabbitmq.connect.ChannelPool
import io.micronaut.rabbitmq.connect.SingleRabbitConnectionFactoryConfig
import spock.lang.Specification

class RpcCancellationSpec extends Specification {

    // https://github.com/micronaut-projects/micronaut-rabbitmq/issues/868
    void "cancelling an RPC removes the direct reply consumer before returning the channel"() {
        given:
        Channel channel = Mock()
        ChannelPool pool = Mock()
        pool.getChannel() >> channel
        def publisher = new ReactorReactivePublisher(pool, new SingleRabbitConnectionFactoryConfig())
        String replyTo = "amq.rabbitmq.reply-to"
        def properties = new AMQP.BasicProperties.Builder().replyTo(replyTo).build()
        def request = new RabbitPublishState("", "rpc.requests", false, properties, new byte[0])

        when:
        def subscription = publisher.publishAndReply(request).subscribe()

        then:
        1 * channel.basicConsume(replyTo, true, _ as Consumer) >> "reply-consumer"
        1 * channel.basicPublish("", "rpc.requests", false, _ as AMQP.BasicProperties, _ as byte[])

        when:
        subscription.dispose()

        then:
        1 * channel.basicCancel("reply-consumer")

        then:
        1 * pool.returnChannel(channel)
    }
}
