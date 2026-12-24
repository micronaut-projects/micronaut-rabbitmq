package io.micronaut.rabbitmq.docs.consumer.acknowledge.`type`

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.{Test, TestInstance}

import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest
@Property(name = "spec.name", value = "AcknowledgeSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AcknowledgeSpec extends RabbitMQProperties:

  @Test
  def testAckingWithAcknowledgement(productClient: ProductClient, productListener: ProductListener): Unit =
    // tag::producer[]
    productClient.send("message body".getBytes)
    productClient.send("message body".getBytes)
    productClient.send("message body".getBytes)
    productClient.send("message body".getBytes)
    // end::producer[]

    // the first message is rejected and re-queued
    await().atMost(60, SECONDS).until(() => productListener.messageCount.get == 5)
