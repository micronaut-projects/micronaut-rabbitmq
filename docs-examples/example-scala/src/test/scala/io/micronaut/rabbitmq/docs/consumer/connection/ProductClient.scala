package io.micronaut.rabbitmq.docs.consumer.connection

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Binding, RabbitClient}
// end::imports[]

@Requires(property = "spec.name", value = "ConnectionSpec")
// tag::clazz[]
@RabbitClient // <1>
trait ProductClient:

  @Binding(value = "product", connection = "product-cluster") // <2>
  def send(data: Array[Byte]): Unit // <3>
// end::clazz[]
