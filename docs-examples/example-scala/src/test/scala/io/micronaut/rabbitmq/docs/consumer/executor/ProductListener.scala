package io.micronaut.rabbitmq.docs.consumer.executor

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "CustomExecutorSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messages = CopyOnWriteArrayList[String]()

  @Queue(value = "product", executor = "product-listener") // <1>
  def receive(data: Array[Byte]): Unit =
    messages.add(String(data))
    println(s"Scala received ${data.length} bytes from RabbitMQ")
// end::clazz[]
