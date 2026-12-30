package io.micronaut.rabbitmq.docs.parameters

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Binding, Mandatory, RabbitClient}
// end::imports[]

@Requires(property = "spec.name", value = "MandatorySpec")
// tag::clazz[]
@RabbitClient
trait MandatoryProductClient:

  @Binding("product")
  @Mandatory // <1>
  def send(data: Array[Byte]): Unit

  @Binding("product")
  def send(@Mandatory mandatory: Boolean, data: Array[Byte]): Unit // <2>
// end::clazz[]
