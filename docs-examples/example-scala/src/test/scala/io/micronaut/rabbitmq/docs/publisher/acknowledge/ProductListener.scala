package io.micronaut.rabbitmq.docs.publisher.acknowledge

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "PublisherAcknowledgeSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messageLengths = CopyOnWriteArrayList[Int]()

  @Queue("product")
  def receive(data: Array[Byte]): Unit =
    messageLengths.add(data.length)
// end::clazz[]
