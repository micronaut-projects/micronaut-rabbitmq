package io.micronaut.rabbitmq.docs.consumer.custom.`type`

import com.rabbitmq.client.{AMQP, Envelope}
import io.micronaut.context.ApplicationContext
import io.micronaut.context.annotation.{Executable, Property, Requires}
import io.micronaut.core.bind.DefaultExecutableBinder
import io.micronaut.core.bind.exceptions.UnsatisfiedArgumentException
import io.micronaut.rabbitmq.bind.{RabbitBinderRegistry, RabbitConsumerState}
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.{Inject, Singleton}
import org.junit.jupiter.api.Assertions.{assertEquals, assertThrows}
import org.junit.jupiter.api.{Test, TestInstance}

import scala.compiletime.uninitialized
import scala.jdk.CollectionConverters.*

@MicronautTest
@Property(name = "spec.name", value = "ProductInfoSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProductInfoSpec extends RabbitMQTest:

  @Inject
  var context: ApplicationContext = uninitialized

  @Inject
  var binders: RabbitBinderRegistry = uninitialized

  @Test
  def testUsingACustomTypeBinder(): Unit =
    assertEquals(
      ProductInfo(Some("medium"), 20L, true),
      receive("productSize" -> "medium", "x-product-count" -> "20", "x-product-sealed" -> "true")
    )
    assertEquals(
      ProductInfo(None, 30L, false),
      receive("x-product-count" -> "30", "x-product-sealed" -> "false")
    )

  @Test
  def testMissingHeader(): Unit =
    assertThrows(classOf[UnsatisfiedArgumentException], () => receive("x-product-count" -> "30"))

  private def receive(headers: (String, Object)*): ProductInfo =
    val properties = AMQP.BasicProperties.Builder().headers(headers.toMap.asJava).build()
    val message = RabbitConsumerState(Envelope(1L, false, "", "product"), properties, "body".getBytes, null)
    val method = context.getBeanDefinition(classOf[ProductConsumer])
      .getRequiredMethod[ProductInfo]("receive", classOf[Array[Byte]], classOf[ProductInfo])
    DefaultExecutableBinder[RabbitConsumerState]()
      .bind(method, binders, message)
      .invoke(context.getBean(classOf[ProductConsumer]))

@Requires(property = "spec.name", value = "ProductInfoSpec")
@Singleton
class ProductConsumer:

  @Executable
  def receive(data: Array[Byte], productInfo: ProductInfo): ProductInfo = productInfo
