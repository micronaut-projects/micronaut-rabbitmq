package io.micronaut.rabbitmq.docs.consumer.types

import io.micronaut.context.annotation.Requires
// tag::imports[]
import com.rabbitmq.client.{BasicProperties, Channel, Envelope}
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "TypeBindingSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messages = CopyOnWriteArrayList[String]()

  @Queue("product")
  def receive(
    data: Array[Byte],
    envelope: Envelope, // <1>
    basicProperties: BasicProperties, // <2>
    channel: Channel // <3>
  ): Unit =
    messages.add(
      s"exchange: [${envelope.getExchange}], routingKey: [${envelope.getRoutingKey}], contentType: [${basicProperties.getContentType}]"
    )
// end::clazz[]
