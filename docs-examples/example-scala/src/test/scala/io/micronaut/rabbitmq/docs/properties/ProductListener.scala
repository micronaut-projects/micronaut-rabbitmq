package io.micronaut.rabbitmq.docs.properties

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener, RabbitProperty}
import org.jspecify.annotations.Nullable

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "PropertiesSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messageProperties = CopyOnWriteArrayList[String]()

  @Queue("product")
  @RabbitProperty(name = "x-priority", value = "10", `type` = classOf[Integer]) // <1>
  def receive(
    data: Array[Byte],
    @RabbitProperty("userId") user: String, // <2>
    @Nullable @RabbitProperty contentType: String, // <3>
    appId: String // <4>
  ): Unit =
    messageProperties.add(s"$user|$contentType|$appId")
// end::clazz[]
