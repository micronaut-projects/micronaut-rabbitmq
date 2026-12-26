package io.micronaut.rabbitmq.docs.headers

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.messaging.annotation.MessageHeader
import io.micronaut.rabbitmq.annotation.{Queue, RabbitHeaders, RabbitListener}
import org.jspecify.annotations.Nullable

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "HeadersSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messageProperties = CopyOnWriteArrayList[String]()
  val rawProperties = CopyOnWriteArrayList[String]()

  @Queue("product")
  def receive(
    data: Array[Byte],
    @MessageHeader("x-product-sealed") isSealed: Boolean, // <1>
    @MessageHeader("x-product-count") count: Long, // <2>
    @Nullable @MessageHeader productSize: String // <3>
  ): Unit =
    messageProperties.add(s"$isSealed|$count|$productSize")

  @Queue("product")
  def receive(
    data: Array[Byte],
    @RabbitHeaders headers: java.util.Map[String, Object] // <4>
  ): Unit =
    rawProperties.add(
      s"${headers.get("x-product-sealed")}|${headers.get("x-product-count")}|${headers.get("productSize")}"
    )
// end::clazz[]
