package io.micronaut.rabbitmq.docs

import io.micronaut.rabbitmq.testcontainers.RabbitMQ
import io.micronaut.test.support.TestPropertyProvider

/** Connects the application of a test to the RabbitMQ test container. */
trait RabbitMQProperties extends TestPropertyProvider:

  override def getProperties: java.util.Map[String, String] = RabbitMQ.getProperties
