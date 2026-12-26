package io.micronaut.rabbitmq.docs.consumer.custom.annotation

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.{Test, TestInstance}

import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest
@Property(name = "spec.name", value = "DeliveryTagSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DeliveryTagSpec extends RabbitMQProperties:

  @Test
  def testUsingACustomAnnotationBinder(productClient: ProductClient, productListener: ProductListener): Unit =
    // tag::producer[]
    productClient.send("body".getBytes)
    productClient.send("body2".getBytes)
    productClient.send("body3".getBytes)
    // end::producer[]

    await().atMost(60, SECONDS).until(() => productListener.messages == java.util.Set.of(1L, 2L, 3L))
