package io.micronaut.rabbitmq.docs.consumer.executor

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.{Test, TestInstance}

import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest(rebuildContext = true)
@Property(name = "micronaut.executors.product-listener.type", value = "FIXED")
@Property(name = "spec.name", value = "CustomExecutorSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CustomExecutorSpec extends RabbitMQProperties:

  @Test
  def testProductClientAndListener(productClient: ProductClient, productListener: ProductListener): Unit =
    // tag::producer[]
    productClient.send("custom-executor-test".getBytes)
    // end::producer[]

    await().atMost(60, SECONDS).until(() => productListener.messages == java.util.List.of("custom-executor-test"))
