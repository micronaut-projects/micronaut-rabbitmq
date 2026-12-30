package io.micronaut.rabbitmq.docs

// tag::clazz[]
import com.rabbitmq.client.Channel
import io.micronaut.rabbitmq.connect.ChannelInitializer
import jakarta.inject.Singleton

import scala.jdk.CollectionConverters.*

@Singleton // <1>
class ChannelPoolListener extends ChannelInitializer: // <2>

  override def initialize(channel: Channel, name: String): Unit = // <3>
    //docs/quickstart
    val args = Map[String, Object]("x-max-priority" -> Int.box(100))
    channel.queueDeclare("product", false, false, false, args.asJava) // <4>

    //docs/exchange
    channel.exchangeDeclare("animals", "headers", false)
    channel.queueDeclare("snakes", false, false, false, null)
    channel.queueDeclare("cats", false, false, false, null)

    val catArgs = Map[String, Object]("x-match" -> "all", "animalType" -> "Cat")
    channel.queueBind("cats", "animals", "", catArgs.asJava)

    val snakeArgs = Map[String, Object]("x-match" -> "all", "animalType" -> "Snake")
    channel.queueBind("snakes", "animals", "", snakeArgs.asJava)
// end::clazz[]
