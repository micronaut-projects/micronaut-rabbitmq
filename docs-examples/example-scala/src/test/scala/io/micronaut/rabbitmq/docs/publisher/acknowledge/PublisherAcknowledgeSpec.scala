package io.micronaut.rabbitmq.docs.publisher.acknowledge

import com.rabbitmq.client.Connection
import io.micronaut.context.annotation.Property
import io.micronaut.rabbitmq.docs.RabbitMQTest
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.{Test, TestInstance}
import org.reactivestreams.{Subscriber, Subscription}

import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicInteger

@MicronautTest
@Property(name = "spec.name", value = "PublisherAcknowledgeSpec")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PublisherAcknowledgeSpec extends RabbitMQTest:

  @Test
  def testPublisherAcknowledgement(productClient: ProductClient, connection: Connection): Unit =
    val successCount = AtomicInteger()
    val errorCount = AtomicInteger()

    // tag::producer[]
    val publisher = productClient.sendPublisher("publisher body".getBytes)
    val future = productClient.sendFuture("future body".getBytes)

    val subscriber = new Subscriber[Void]:
      override def onSubscribe(subscription: Subscription): Unit = ()

      override def onNext(value: Void): Unit =
        throw UnsupportedOperationException("Should never be called")

      override def onError(throwable: Throwable): Unit =
        // if an error occurs
        errorCount.incrementAndGet()

      override def onComplete(): Unit =
        // if the publish was acknowledged
        successCount.incrementAndGet()
    publisher.subscribe(subscriber)

    future.whenComplete { (_, throwable) =>
      if throwable == null then successCount.incrementAndGet()
      else errorCount.incrementAndGet()
    }
    // end::producer[]

    await().atMost(60, SECONDS).until(() => successCount.get + errorCount.get == 2)
    assertEquals(0, errorCount.get)

    val messages = takeMessages(connection, "product", 2)
    assertEquals(Set("publisher body", "future body"), messages.map(message => String(message.getBody)).toSet)
