package io.micronaut.rabbitmq.docs.consumer.custom.annotation

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Binding, RabbitClient}
// end::imports[]

@Requires(property = "spec.name", value = "DeliveryTagSpec")
// tag::clazz[]
@RabbitClient
trait ProductClient:

  @Binding("product")
  def send(data: Array[Byte]): Unit
// end::clazz[]
