package io.micronaut.rabbitmq.docs.headers

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.messaging.annotation.MessageHeader
import io.micronaut.rabbitmq.annotation.{Binding, RabbitClient, RabbitHeaders}
import org.jspecify.annotations.Nullable
// end::imports[]

@Requires(property = "spec.name", value = "HeadersSpec")
// tag::clazz[]
@RabbitClient
@MessageHeader(name = "x-product-sealed", value = "true") // <1>
@MessageHeader(name = "productSize", value = "large")
trait ProductClient:

  @Binding("product")
  @MessageHeader(name = "x-product-count", value = "10") // <2>
  @MessageHeader(name = "productSize", value = "small")
  def send(data: Array[Byte]): Unit

  @Binding("product")
  def send(
    @Nullable @MessageHeader productSize: String, // <3>
    @MessageHeader("x-product-count") count: Long,
    data: Array[Byte]
  ): Unit

  @Binding("product")
  def send(
    @RabbitHeaders headers: java.util.Map[String, Object], // <4>
    data: Array[Byte]
  ): Unit
// end::clazz[]
