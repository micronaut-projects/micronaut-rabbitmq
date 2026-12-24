package io.micronaut.rabbitmq.docs.consumer.acknowledge.`type`

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}
import io.micronaut.rabbitmq.bind.RabbitAcknowledgement

import java.util.concurrent.atomic.AtomicInteger
// end::imports[]

@Requires(property = "spec.name", value = "AcknowledgeSpec")
// tag::clazz[]
@RabbitListener
class ProductListener:

  val messageCount = AtomicInteger()

  @Queue("product") // <1>
  def receive(data: Array[Byte], acknowledgement: RabbitAcknowledgement): Unit = // <2>
    val count = messageCount.getAndIncrement()
    if count == 0 then
      acknowledgement.nack(false, true) // <3>
    else if count > 3 then
      acknowledgement.ack(true) // <4>
// end::clazz[]
