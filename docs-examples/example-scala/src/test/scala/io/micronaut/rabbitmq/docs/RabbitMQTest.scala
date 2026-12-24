package io.micronaut.rabbitmq.docs

import com.rabbitmq.client.{Connection, GetResponse}
import io.micronaut.rabbitmq.testcontainers.RabbitMQ
import io.micronaut.test.support.TestPropertyProvider
import org.awaitility.Awaitility.await

import java.util.concurrent.TimeUnit.SECONDS
import scala.collection.mutable.ListBuffer
import scala.util.Using

/** Connects the application of a test to the RabbitMQ test container and reads the messages it sent. */
trait RabbitMQTest extends TestPropertyProvider:

  override def getProperties: java.util.Map[String, String] = RabbitMQ.getProperties

  /** Takes the given number of messages from a queue, waiting for them to arrive. */
  def takeMessages(connection: Connection, queue: String, count: Int): Seq[GetResponse] =
    val messages = ListBuffer[GetResponse]()
    Using.resource(connection.createChannel()) { channel =>
      await().atMost(60, SECONDS).until { () =>
        messages ++= Option(channel.basicGet(queue, true))
        messages.size == count
      }
    }
    messages.toSeq
