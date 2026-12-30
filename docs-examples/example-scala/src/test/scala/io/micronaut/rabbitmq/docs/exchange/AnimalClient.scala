package io.micronaut.rabbitmq.docs.exchange

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.messaging.annotation.MessageHeader
import io.micronaut.rabbitmq.annotation.RabbitClient
// end::imports[]

@Requires(property = "spec.name", value = "CustomExchangeSpec")
// tag::clazz[]
@RabbitClient("animals") // <1>
trait AnimalClient:

  def send(@MessageHeader animalType: String, animal: Animal): Unit // <2>

  def send(animal: Animal): Unit = // <3>
    send(animal.getClass.getSimpleName, animal)
// end::clazz[]
