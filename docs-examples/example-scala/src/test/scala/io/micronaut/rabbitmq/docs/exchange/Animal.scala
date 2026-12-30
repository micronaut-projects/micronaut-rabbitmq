package io.micronaut.rabbitmq.docs.exchange

import io.micronaut.serde.annotation.Serdeable

trait Animal:
  def name: String

@Serdeable
case class Cat(name: String, lives: Int) extends Animal

@Serdeable
case class Snake(name: String, venomous: Boolean) extends Animal
