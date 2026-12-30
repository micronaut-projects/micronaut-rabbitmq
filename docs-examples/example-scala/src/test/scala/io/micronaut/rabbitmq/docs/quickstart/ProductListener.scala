package io.micronaut.rabbitmq.docs.quickstart

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "QuickstartSpec")
// tag::clazz[]
@RabbitListener // <1>
class ProductListener:

  val messages = CopyOnWriteArrayList[String]()

  @Queue("product") // <2>
  def receive(data: Array[Byte]): Unit = // <3>
    messages.add(String(data))
    println(s"Scala received ${data.length} bytes from RabbitMQ")
// end::clazz[]
