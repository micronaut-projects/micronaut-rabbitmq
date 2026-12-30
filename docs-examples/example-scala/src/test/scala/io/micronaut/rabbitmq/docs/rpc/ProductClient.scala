package io.micronaut.rabbitmq.docs.rpc

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Binding, RabbitClient, RabbitProperty}
import org.reactivestreams.Publisher
// end::imports[]

@Requires(property = "spec.name", value = "RpcUppercaseSpec")
// tag::clazz[]
@RabbitClient
@RabbitProperty(name = "replyTo", value = "amq.rabbitmq.reply-to") // <1>
trait ProductClient:

  @Binding("product")
  def send(data: String): String // <2>

  @Binding("product")
  def sendReactive(data: String): Publisher[String] // <3>
// end::clazz[]
