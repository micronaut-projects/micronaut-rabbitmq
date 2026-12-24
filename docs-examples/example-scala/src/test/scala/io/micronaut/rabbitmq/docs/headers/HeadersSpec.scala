package io.micronaut.rabbitmq.docs.headers

import com.rabbitmq.client.Connection
import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance}

import scala.jdk.CollectionConverters.*

@MicronautTest
@Property(name = "spec.name", value = "HeadersSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HeadersSpec extends RabbitMQTest:

  @Test
  def testPublishingHeaders(productClient: ProductClient, connection: Connection): Unit =
    // tag::producer[]
    productClient.send("body".getBytes)
    productClient.send("medium", 20L, "body2".getBytes)
    productClient.send(null, 30L, "body3".getBytes)

    val headers = Map[String, Object]("productSize" -> "large", "x-product-count" -> Long.box(40L))
    productClient.send(headers.asJava, "body4".getBytes)
    // end::producer[]

    val properties = takeMessages(connection, "product", 4).map { message =>
      val headers = message.getProps.getHeaders
      s"${headers.get("x-product-sealed")}|${headers.get("x-product-count")}|${headers.get("productSize")}"
    }
    assertEquals(Set("true|10|small", "true|20|medium", "true|30|null", "true|40|large"), properties.toSet)
