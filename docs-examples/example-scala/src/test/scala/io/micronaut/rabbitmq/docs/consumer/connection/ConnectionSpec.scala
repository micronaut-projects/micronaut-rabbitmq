package io.micronaut.rabbitmq.docs.consumer.connection

import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQProperties
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.{Test, TestInstance}
import scala.jdk.CollectionConverters.*

import java.net.URI
import java.util.concurrent.TimeUnit.SECONDS

@MicronautTest
@Property(name = "spec.name", value = "ConnectionSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ConnectionSpec extends RabbitMQProperties:

  override def getProperties: java.util.Map[String, String] =
    val properties = super.getProperties.asScala
    val uri = URI.create(properties("rabbitmq.uri"))
    (properties ++ Map(
      "rabbitmq.servers.product-cluster.uri" -> uri.toString,
      "rabbitmq.servers.product-cluster.host" -> uri.getHost,
      "rabbitmq.servers.product-cluster.port" -> uri.getPort.toString
    )).asJava

  @Test
  def testProductClientAndListener(productClient: ProductClient, productListener: ProductListener): Unit =
    // tag::producer[]
    productClient.send("connection-test".getBytes)
    // end::producer[]

    await().atMost(60, SECONDS).until(() => productListener.messages == java.util.List.of("connection-test"))
