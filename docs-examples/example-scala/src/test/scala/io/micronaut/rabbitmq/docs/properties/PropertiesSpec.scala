package io.micronaut.rabbitmq.docs.properties

import com.rabbitmq.client.Connection
import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance}

@MicronautTest
@Property(name = "spec.name", value = "PropertiesSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PropertiesSpec extends RabbitMQTest:

  @Test
  def testPublishingProperties(productClient: ProductClient, connection: Connection): Unit =
    // tag::producer[]
    productClient.send("body".getBytes)
    productClient.send("guest", "text/html", "body2".getBytes)
    productClient.send("guest", null, "body3".getBytes)
    // end::producer[]

    val properties = takeMessages(connection, "product", 3).map(_.getProps)
    assertEquals(
      Set("guest|application/json|myApp", "guest|text/html|myApp", "guest|null|myApp"),
      properties.map(p => s"${p.getUserId}|${p.getContentType}|${p.getAppId}").toSet
    )
