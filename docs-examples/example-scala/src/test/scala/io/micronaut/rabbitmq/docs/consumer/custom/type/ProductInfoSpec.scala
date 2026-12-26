package io.micronaut.rabbitmq.docs.consumer.custom.`type`

import com.rabbitmq.client.AMQP
import io.micronaut.context.annotation.Property
import io.micronaut.core.convert.ConversionContext
import io.micronaut.rabbitmq.bind.RabbitConsumerState
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.{Test, TestInstance}

import java.util.concurrent.TimeUnit.SECONDS
import scala.jdk.CollectionConverters.*

@MicronautTest
@Property(name = "spec.name", value = "ProductInfoSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProductInfoSpec extends RabbitMQProperties:

  @Test
  def testUsingACustomTypeBinder(productClient: ProductClient, productListener: ProductListener): Unit =
    // tag::producer[]
    productClient.send("body".getBytes)
    productClient.send("medium", 20L, "body2".getBytes)
    productClient.send(null, 30L, "body3".getBytes)
    // end::producer[]

    val expected = Set(
      ProductInfo(Some("small"), 10L, true),
      ProductInfo(Some("medium"), 20L, true),
      ProductInfo(None, 30L, true)
    )
    await().atMost(60, SECONDS).until(() => productListener.messages.asScala.toSet == expected)

  @Test
  def testMissingHeader(binder: ProductInfoTypeBinder): Unit =
    val properties = AMQP.BasicProperties.Builder().headers(java.util.Map.of("x-product-count", "30")).build()
    val message = RabbitConsumerState(null, properties, "body".getBytes, null)
    assertTrue(binder.bind(ConversionContext.of(binder.argumentType), message).getValue.isEmpty)
