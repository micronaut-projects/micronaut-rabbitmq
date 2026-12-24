package io.micronaut.rabbitmq.docs.exchange

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.rabbitmq.annotation.{Queue, RabbitListener}

import java.util.concurrent.CopyOnWriteArrayList
// end::imports[]

@Requires(property = "spec.name", value = "CustomExchangeSpec")
// tag::clazz[]
@RabbitListener // <1>
class AnimalListener:

  val receivedAnimals = CopyOnWriteArrayList[Animal]()

  @Queue("cats") // <2>
  def receive(cat: Cat): Unit = // <3>
    receivedAnimals.add(cat)

  @Queue("snakes") // <2>
  def receive(snake: Snake): Unit = // <3>
    receivedAnimals.add(snake)
// end::clazz[]
