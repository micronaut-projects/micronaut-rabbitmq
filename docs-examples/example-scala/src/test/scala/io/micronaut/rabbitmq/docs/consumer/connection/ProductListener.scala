package io.micronaut.rabbitmq.docs.consumer.connection

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "ConnectionSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messages = CopyOnWriteArrayList[String]()

  @Queue(value = "product", connection = "product-cluster") // <1>
  def receive(data: Array[Byte]): Unit =
    messages.add(String(data))
    println(s"Scala received ${data.length} bytes from RabbitMQ")
// end::clazz[]
