package io.micronaut.rabbitmq.docs.parameters

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.{Test, TestInstance}
import scala.jdk.CollectionConverters.*

import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest
@Property(name = "spec.name", value = "BindingSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BindingSpec extends RabbitMQProperties:

  @Test
  def testDynamicBinding(productClient: ProductClient, productListener: ProductListener): Unit =
    // tag::producer[]
    productClient.send("message body".getBytes)
    productClient.send("product", "message body2".getBytes)
    // end::producer[]

    await().atMost(60, SECONDS).until(() => productListener.messageLengths.asScala.toSet == Set(12, 13))
