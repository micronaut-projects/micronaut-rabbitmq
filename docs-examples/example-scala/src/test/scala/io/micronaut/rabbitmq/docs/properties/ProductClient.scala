package io.micronaut.rabbitmq.docs.properties

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Binding, RabbitClient, RabbitProperty}
import org.jspecify.annotations.Nullable
// end::imports[]

@Requires(property = "spec.name", value = "PropertiesSpec")
// tag::clazz[]
@RabbitClient
@RabbitProperty(name = "appId", value = "myApp") // <1>
@RabbitProperty(name = "userId", value = "admin")
trait ProductClient:

  @Binding("product")
  @RabbitProperty(name = "contentType", value = "application/json") // <2>
  @RabbitProperty(name = "userId", value = "guest")
  def send(data: Array[Byte]): Unit

  @Binding("product")
  def send(
    @RabbitProperty("userId") user: String,
    @Nullable @RabbitProperty contentType: String, // <3>
    data: Array[Byte]
  ): Unit
// end::clazz[]
