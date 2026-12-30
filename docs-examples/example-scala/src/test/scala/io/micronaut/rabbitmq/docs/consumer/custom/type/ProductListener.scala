package io.micronaut.rabbitmq.docs.consumer.custom.`type`

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "ProductInfoSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messages = CopyOnWriteArrayList[ProductInfo]()

  @Queue("product")
  def receive(data: Array[Byte], productInfo: ProductInfo): Unit = // <1>
    messages.add(productInfo)
// end::clazz[]
