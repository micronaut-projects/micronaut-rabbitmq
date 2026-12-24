package io.micronaut.rabbitmq.docs.rpc

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance}
import reactor.core.publisher.Mono

@MicronautTest
@Property(name = "spec.name", value = "RpcUppercaseSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RpcUppercaseSpec extends RabbitMQProperties:

  @Test
  def testProductClientAndListener(productClient: ProductClient): Unit =
    // tag::producer[]
    assertEquals("RPC", productClient.send("rpc"))
    assertEquals("HELLO", Mono.from(productClient.sendReactive("hello")).block())
    // end::producer[]
