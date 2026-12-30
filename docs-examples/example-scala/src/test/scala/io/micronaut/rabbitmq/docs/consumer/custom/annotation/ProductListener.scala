package io.micronaut.rabbitmq.docs.consumer.custom.annotation

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.ConcurrentHashMap
// end::imports[]

@Requires(property = "spec.name", value = "DeliveryTagSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messages = ConcurrentHashMap.newKeySet[Long]()

  @Queue("product")
  def receive(data: Array[Byte], @DeliveryTag tag: Long): Unit = // <1>
    messages.add(tag)
// end::clazz[]
