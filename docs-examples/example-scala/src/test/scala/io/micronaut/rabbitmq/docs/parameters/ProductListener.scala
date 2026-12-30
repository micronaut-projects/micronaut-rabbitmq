package io.micronaut.rabbitmq.docs.parameters

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "BindingSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messageLengths = CopyOnWriteArrayList[Int]()

  @Queue("product") // <1>
  def receive(data: Array[Byte]): Unit =
    messageLengths.add(data.length)
// end::clazz[]
