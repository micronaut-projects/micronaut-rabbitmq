package io.micronaut.rabbitmq.docs.consumer.concurrent

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Binding, RabbitClient}
// end::imports[]

@Requires(property = "spec.name", value = "ConcurrentSpec")
// tag::clazz[]
@RabbitClient // <1>
trait ProductClient:

  @Binding("product") // <2>
  def send(data: Array[Byte]): Unit // <3>
// end::clazz[]
