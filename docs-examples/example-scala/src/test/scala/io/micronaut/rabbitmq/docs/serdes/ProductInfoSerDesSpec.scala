package io.micronaut.rabbitmq.docs.serdes

import com.rabbitmq.client.Connection
import io.micronaut.context.annotation.Property
import io.micronaut.core.`type`.Argument
import io.micronaut.rabbitmq.bind.RabbitConsumerState
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.rabbitmq.serdes.RabbitMessageSerDesRegistry
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.junit.jupiter.api.Assertions.{assertEquals, assertTrue}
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
      Set("10|true|small", "20|true|medium", "30|false"),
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

  @Test
  def testOnlyTheProductTypeUsesTheCustomSerDes(serDesRegistry: RabbitMessageSerDesRegistry, serDes: ProductInfoSerDes): Unit =
    assertTrue(serDesRegistry.findSerdes(Argument.of(classOf[Object])).filter(_ == serDes).isEmpty)

  @Test
  def testSizesAreKeptAsTheyAre(serDes: ProductInfoSerDes): Unit =
    for size <- List(None, Some(""), Some("null"), Some("a|b")) do
      val productInfo = ProductInfo(size, 10L, true)
      val body = serDes.serialize(productInfo, null)
      assertEquals(
        productInfo,
        serDes.deserialize(RabbitConsumerState(null, null, body, null), Argument.of(classOf[ProductInfo]))
      )
