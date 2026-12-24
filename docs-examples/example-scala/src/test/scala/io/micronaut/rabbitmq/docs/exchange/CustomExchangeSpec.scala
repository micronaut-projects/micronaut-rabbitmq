package io.micronaut.rabbitmq.docs.exchange

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.{Test, TestInstance}
import scala.jdk.CollectionConverters.*

import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest
@Property(name = "spec.name", value = "CustomExchangeSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CustomExchangeSpec extends RabbitMQProperties:

  @Test
  def testUsingACustomExchange(client: AnimalClient, listener: AnimalListener): Unit =
    val animals = Set(
      Cat("Whiskers", 9),
      Cat("Mr. Bigglesworth", 8),
      Snake("Buttercup", false),
      Snake("Monty the Python", true)
    )
    animals.foreach(client.send(_))

    await().atMost(60, SECONDS).until(() => listener.receivedAnimals.asScala.toSet == animals)
