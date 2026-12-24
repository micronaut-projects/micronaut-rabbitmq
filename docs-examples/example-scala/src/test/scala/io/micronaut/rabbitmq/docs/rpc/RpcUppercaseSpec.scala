package io.micronaut.rabbitmq.docs.rpc

import com.rabbitmq.client.{AMQP, CancelCallback, Connection, DeliverCallback}
import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance, Timeout}
import reactor.core.publisher.Mono

import scala.util.Using

@MicronautTest
@Property(name = "spec.name", value = "RpcUppercaseSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RpcUppercaseSpec extends RabbitMQTest:

  @Test
  @Timeout(60)
  def testProductClient(productClient: ProductClient, connection: Connection): Unit =
    Using.resource(connection.createChannel()) { channel =>
      val reply: DeliverCallback = (_, message) =>
        val properties = AMQP.BasicProperties.Builder()
          .correlationId(message.getProperties.getCorrelationId)
          .build()
        channel.basicPublish("", message.getProperties.getReplyTo, properties, String(message.getBody).toUpperCase.getBytes)
      val ignoreCancel: CancelCallback = _ => ()
      channel.basicConsume("product", true, reply, ignoreCancel)

      // tag::producer[]
      assertEquals("RPC", productClient.send("rpc"))
      assertEquals("HELLO", Mono.from(productClient.sendReactive("hello")).block())
      // end::producer[]
    }
