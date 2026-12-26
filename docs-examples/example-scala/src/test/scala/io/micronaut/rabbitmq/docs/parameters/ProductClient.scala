package io.micronaut.rabbitmq.docs.parameters

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Binding, RabbitClient}
// end::imports[]

@Requires(property = "spec.name", value = "BindingSpec")
// tag::clazz[]
@RabbitClient
trait ProductClient:

  @Binding("product") // <1>
  def send(data: Array[Byte]): Unit

  def send(@Binding binding: String, data: Array[Byte]): Unit // <2>
// end::clazz[]
