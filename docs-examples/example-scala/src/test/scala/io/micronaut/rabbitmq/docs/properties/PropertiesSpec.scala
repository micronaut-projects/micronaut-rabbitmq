package io.micronaut.rabbitmq.docs.properties

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.{Test, TestInstance}
import scala.jdk.CollectionConverters.*

import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest
@Property(name = "spec.name", value = "PropertiesSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PropertiesSpec extends RabbitMQProperties:

  @Test
  def testPublishingAndReceivingProperties(productClient: ProductClient, productListener: ProductListener): Unit =
    // tag::producer[]
    productClient.send("body".getBytes)
    productClient.send("guest", "text/html", "body2".getBytes)
    productClient.send("guest", null, "body3".getBytes)
    // end::producer[]

    val expected = Set("guest|application/json|myApp", "guest|text/html|myApp", "guest|null|myApp")
    await().atMost(60, SECONDS).until(() => productListener.messageProperties.asScala.toSet == expected)
