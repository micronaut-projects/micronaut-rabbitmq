package io.micronaut.rabbitmq.docs.parameters

import com.rabbitmq.client.Connection
import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance}

@MicronautTest
@Property(name = "spec.name", value = "BindingSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BindingSpec extends RabbitMQTest:

  @Test
  def testDynamicBinding(productClient: ProductClient, connection: Connection): Unit =
    // tag::producer[]
    productClient.send("message body".getBytes)
    productClient.send("product", "message body2".getBytes)
    // end::producer[]

    val messages = takeMessages(connection, "product", 2)
    assertEquals(Set("message body", "message body2"), messages.map(message => String(message.getBody)).toSet)
