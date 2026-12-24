package io.micronaut.rabbitmq.docs.serdes

import com.rabbitmq.client.Connection
import io.micronaut.context.annotation.Property
import io.micronaut.core.`type`.Argument
import io.micronaut.rabbitmq.bind.RabbitConsumerState
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.rabbitmq.serdes.RabbitMessageSerDesRegistry
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance}

@MicronautTest
@Property(name = "spec.name", value = "ProductInfoSerDesSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProductInfoSerDesSpec extends RabbitMQTest:

  @Test
  def testUsingACustomSerDes(
    productClient: ProductClient,
    connection: Connection,
    serDesRegistry: RabbitMessageSerDesRegistry
  ): Unit =
    // tag::producer[]
    productClient.send(ProductInfo(Some("small"), 10L, true))
    productClient.send(ProductInfo(Some("medium"), 20L, true))
    productClient.send(ProductInfo(None, 30L, false))
    // end::producer[]

    val messages = takeMessages(connection, "product", 3)
    assertEquals(
      Set("small|10|true", "medium|20|true", "null|30|false"),
      messages.map(message => String(message.getBody)).toSet
    )

    val argument = Argument.of(classOf[ProductInfo])
    val serDes = serDesRegistry.findSerdes(argument).orElseThrow()
    val received = messages.map { message =>
      serDes.deserialize(RabbitConsumerState(message.getEnvelope, message.getProps, message.getBody, null), argument)
    }
    assertEquals(
      Set(ProductInfo(Some("small"), 10L, true), ProductInfo(Some("medium"), 20L, true), ProductInfo(None, 30L, false)),
      received.toSet
    )
