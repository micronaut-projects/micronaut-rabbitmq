package io.micronaut.rabbitmq.docs.consumer.types

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.{Test, TestInstance}
import scala.jdk.CollectionConverters.*

import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest
@Property(name = "spec.name", value = "TypeBindingSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TypeBindingSpec extends RabbitMQProperties:

  @Test
  def testBindingByType(productClient: ProductClient, productListener: ProductListener): Unit =
    // tag::producer[]
    productClient.send("body".getBytes, "text/html")
    productClient.send("body2".getBytes, "application/json")
    productClient.send("body3".getBytes, "text/xml")
    // end::producer[]

    val expected = Set("text/html", "application/json", "text/xml")
      .map(contentType => s"exchange: [], routingKey: [product], contentType: [$contentType]")
    await().atMost(60, SECONDS).until(() => productListener.messages.asScala.toSet == expected)
