package io.micronaut.rabbitmq.docs.serdes

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "ProductInfoSerDesSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messages = CopyOnWriteArrayList[ProductInfo]()

  @Queue("product")
  def receive(productInfo: ProductInfo): Unit = // <1>
    messages.add(productInfo)
// end::clazz[]
