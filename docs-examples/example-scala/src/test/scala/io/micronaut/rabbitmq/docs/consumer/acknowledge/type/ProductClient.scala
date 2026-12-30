package io.micronaut.rabbitmq.docs.consumer.acknowledge.`type`

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Binding, RabbitClient}
// end::imports[]

@Requires(property = "spec.name", value = "AcknowledgeSpec")
// tag::clazz[]
@RabbitClient // <1>
trait ProductClient:

  @Binding("product") // <2>
  def send(data: Array[Byte]): Unit // <3>
// end::clazz[]
