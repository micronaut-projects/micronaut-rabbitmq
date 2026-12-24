package io.micronaut.rabbitmq.docs.parameters

import io.micronaut.context.annotation.Requires
// tag::imports[]
import com.rabbitmq.client.{AMQP, Channel, ReturnListener}
import io.micronaut.rabbitmq.connect.ChannelInitializer
import jakarta.inject.Singleton
// end::imports[]

@Requires(property = "spec.name", value = "MandatorySpec")
// tag::clazz[]
@Singleton
class MyReturnListener extends ChannelInitializer, ReturnListener:

  override def initialize(channel: Channel, name: String): Unit =
    channel.addReturnListener(this) // <1>

  override def handleReturn(
    replyCode: Int,
    replyText: String,
    exchange: String,
    routingKey: String,
    properties: AMQP.BasicProperties,
    body: Array[Byte]
  ): Unit =
    () // <2>
// end::clazz[]
