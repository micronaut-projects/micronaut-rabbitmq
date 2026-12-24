package io.micronaut.rabbitmq.docs.consumer.concurrent

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.{Test, TestInstance}

import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest
@Property(name = "spec.name", value = "ConcurrentSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ConcurrentSpec extends RabbitMQProperties:

  @Test
  def testConcurrentConsumers(productClient: ProductClient, productListener: ProductListener): Unit =
    for _ <- 1 to 4 do productClient.send("body".getBytes)

    await().atMost(60, SECONDS).until(() => productListener.threads.size == 4)
