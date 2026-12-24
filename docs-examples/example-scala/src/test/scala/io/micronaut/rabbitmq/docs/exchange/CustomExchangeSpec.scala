package io.micronaut.rabbitmq.docs.exchange

import com.rabbitmq.client.Connection
import io.micronaut.context.annotation.Property
import io.micronaut.json.JsonMapper
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance}

@MicronautTest
@Property(name = "spec.name", value = "CustomExchangeSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CustomExchangeSpec extends RabbitMQTest:

  @Test
  def testUsingACustomExchange(client: AnimalClient, connection: Connection, jsonMapper: JsonMapper): Unit =
    val cats = Seq(Cat("Whiskers", 9), Cat("Mr. Bigglesworth", 8))
    val snakes = Seq(Snake("Buttercup", false), Snake("Monty the Python", true))
    (cats ++ snakes).foreach(client.send(_))

    val receivedCats = takeMessages(connection, "cats", 2)
    assertEquals(cats, receivedCats.map(message => jsonMapper.readValue(message.getBody, classOf[Cat])))
    val receivedSnakes = takeMessages(connection, "snakes", 2)
    assertEquals(snakes, receivedSnakes.map(message => jsonMapper.readValue(message.getBody, classOf[Snake])))
