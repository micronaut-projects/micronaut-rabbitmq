package io.micronaut.rabbitmq.docs.consumer.custom.annotation

import com.rabbitmq.client.{AMQP, Envelope}
import io.micronaut.context.ApplicationContext
import io.micronaut.context.annotation.{Executable, Property, Requires}
import io.micronaut.core.bind.DefaultExecutableBinder
import io.micronaut.rabbitmq.bind.{RabbitBinderRegistry, RabbitConsumerState}
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Singleton
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance}

@MicronautTest
@Property(name = "spec.name", value = "DeliveryTagSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DeliveryTagSpec extends RabbitMQTest:

  @Test
  def testUsingACustomAnnotationBinder(context: ApplicationContext, binders: RabbitBinderRegistry): Unit =
    val message = RabbitConsumerState(
      Envelope(3L, false, "", "product"), AMQP.BasicProperties(), "body".getBytes, null)
    val method = context.getBeanDefinition(classOf[ProductConsumer])
      .getRequiredMethod[String]("receive", classOf[Array[Byte]], classOf[Long])

    val result = DefaultExecutableBinder[RabbitConsumerState]()
      .bind(method, binders, message)
      .invoke(context.getBean(classOf[ProductConsumer]))

    assertEquals("body|3", result)

@Requires(property = "spec.name", value = "DeliveryTagSpec")
@Singleton
class ProductConsumer:

  @Executable
  def receive(data: Array[Byte], @DeliveryTag tag: Long): String = s"${String(data)}|$tag"
