package io.micronaut.rabbitmq.docs.quickstart

import com.rabbitmq.client.Connection
import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance}

@MicronautTest
@Property(name = "spec.name", value = "QuickstartSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class QuickstartSpec extends RabbitMQTest:

  @Test
  def testProductClient(productClient: ProductClient, connection: Connection): Unit =
    // tag::producer[]
    productClient.send("quickstart".getBytes)
    // end::producer[]

    val messages = takeMessages(connection, "product", 1)
    assertEquals(Seq("quickstart"), messages.map(message => String(message.getBody)))
