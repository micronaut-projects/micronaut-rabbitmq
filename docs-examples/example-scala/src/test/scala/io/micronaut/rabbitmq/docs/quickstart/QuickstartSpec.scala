package io.micronaut.rabbitmq.docs.quickstart

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.{Test, TestInstance}

import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest
@Property(name = "spec.name", value = "QuickstartSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class QuickstartSpec extends RabbitMQProperties:

  @Test
  def testProductClientAndListener(productClient: ProductClient, productListener: ProductListener): Unit =
    // tag::producer[]
    productClient.send("quickstart".getBytes)
    // end::producer[]

    await().atMost(60, SECONDS).until(() => productListener.messages == java.util.List.of("quickstart"))
