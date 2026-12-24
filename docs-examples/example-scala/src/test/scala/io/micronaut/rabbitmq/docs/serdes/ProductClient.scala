package io.micronaut.rabbitmq.docs.serdes

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.messaging.annotation.MessageBody
import io.micronaut.rabbitmq.annotation.{Binding, RabbitClient}
// end::imports[]

@Requires(property = "spec.name", value = "ProductInfoSerDesSpec")
// tag::clazz[]
@RabbitClient
trait ProductClient:

  @Binding("product")
  def send(@MessageBody data: ProductInfo): Unit
// end::clazz[]
