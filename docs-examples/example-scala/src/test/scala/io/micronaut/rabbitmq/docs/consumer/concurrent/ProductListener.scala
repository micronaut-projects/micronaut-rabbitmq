package io.micronaut.rabbitmq.docs.consumer.concurrent

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.CopyOnWriteArraySet
// end::imports[]

@Requires(property = "spec.name", value = "ConcurrentSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val threads = CopyOnWriteArraySet[String]()

  @Queue(value = "product", numberOfConsumers = "5") // <1>
  def receive(data: Array[Byte]): Unit =
    threads.add(Thread.currentThread.getName) // <2>
    Thread.sleep(500)
// end::clazz[]
