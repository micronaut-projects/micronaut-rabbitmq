package io.micronaut.rabbitmq.docs.publisher.acknowledge

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Binding, RabbitClient}
import org.reactivestreams.Publisher

import java.util.concurrent.CompletableFuture
// end::imports[]

@Requires(property = "spec.name", value = "PublisherAcknowledgeSpec")
// tag::clazz[]
@RabbitClient
trait ProductClient:

  @Binding("product")
  def sendPublisher(data: Array[Byte]): Publisher[Void] // <1>

  @Binding("product")
  def sendFuture(data: Array[Byte]): CompletableFuture[Void] // <2>
// end::clazz[]
