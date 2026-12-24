package io.micronaut.rabbitmq.docs.consumer.connection

import com.rabbitmq.client.Connection
import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Named
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance}

@MicronautTest
@Property(name = "spec.name", value = "ConnectionSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ConnectionSpec extends RabbitMQTest:

  // Only the named connection is configured
  override def getProperties: java.util.Map[String, String] =
    java.util.Map.of("rabbitmq.servers.product-cluster.uri", super.getProperties.get("rabbitmq.uri"))

  @Test
  def testProductClient(productClient: ProductClient, @Named("product-cluster") connection: Connection): Unit =
    productClient.send("connection-test".getBytes)

    val messages = takeMessages(connection, "product", 1)
    assertEquals(Seq("connection-test"), messages.map(message => String(message.getBody)))
