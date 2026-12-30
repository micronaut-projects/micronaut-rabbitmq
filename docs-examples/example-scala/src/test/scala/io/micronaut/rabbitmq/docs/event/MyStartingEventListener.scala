package io.micronaut.rabbitmq.docs.event

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.context.event.ApplicationEventListener
import io.micronaut.rabbitmq.event.RabbitConsumerStarting
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory
// end::imports[]

@Requires(property = "spec.name", value = "RabbitListenerEventsSpec")
// tag::clazz[]
@Singleton
class MyStartingEventListener extends ApplicationEventListener[RabbitConsumerStarting]:

  private val LOG = LoggerFactory.getLogger(classOf[MyStartingEventListener])

  override def onApplicationEvent(event: RabbitConsumerStarting): Unit =
    LOG.info("RabbitMQ consumer: {} (method: {}) is subscribing to: {}", event.getSource, event.getMethod, event.getQueue)
// end::clazz[]
