package io.micronaut.rabbitmq.docs.headers

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{BeforeEach, Test, TestInstance}
import scala.jdk.CollectionConverters.*

import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest
@Property(name = "spec.name", value = "HeadersSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HeadersSpec extends RabbitMQProperties:

  private val expected = Set("true|10|small", "true|20|medium", "true|30|null", "true|40|large")

  @BeforeEach
  def clearListener(productListener: ProductListener): Unit =
    productListener.messageProperties.clear()
    productListener.rawProperties.clear()

  @Test
  def testPublishingAndReceivingHeaders(productClient: ProductClient, productListener: ProductListener): Unit =
    // tag::producer[]
    productClient.send("body".getBytes)
    productClient.send("medium", 20L, "body2".getBytes)
    productClient.send(null, 30L, "body3".getBytes)

    val headers = Map[String, Object]("productSize" -> "large", "x-product-count" -> Long.box(40L))
    productClient.send(headers.asJava, "body4".getBytes)
    // end::producer[]

    await().atMost(60, SECONDS).until(() =>
      (productListener.messageProperties.asScala ++ productListener.rawProperties.asScala).toSet == expected
    )

  @Test
  def testBothListenerMethodsBindAllHeaders(productClient: ProductClient, productListener: ProductListener): Unit =
    // RabbitMQ delivers to the two methods in turn, so each of them gets one of two equal messages
    def sendTwice(send: => Unit): Unit =
      send
      send

    sendTwice(productClient.send("body".getBytes))
    sendTwice(productClient.send("medium", 20L, "body".getBytes))
    sendTwice(productClient.send(null, 30L, "body".getBytes))
    sendTwice(productClient.send(java.util.Map.of[String, Object]("productSize", "large", "x-product-count", Long.box(40L)), "body".getBytes))

    await().atMost(60, SECONDS).untilAsserted(() =>
      assertEquals(expected, productListener.messageProperties.asScala.toSet)
      assertEquals(expected, productListener.rawProperties.asScala.toSet)
    )
