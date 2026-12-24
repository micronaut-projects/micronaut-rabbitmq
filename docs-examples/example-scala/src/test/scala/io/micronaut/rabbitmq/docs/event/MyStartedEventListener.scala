package io.micronaut.rabbitmq.docs.event

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.context.event.ApplicationEventListener
import io.micronaut.rabbitmq.event.RabbitConsumerStarted
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory
// end::imports[]

@Requires(property = "spec.name", value = "RabbitListenerEventsSpec")
// tag::clazz[]
@Singleton
class MyStartedEventListener extends ApplicationEventListener[RabbitConsumerStarted]:

  private val LOG = LoggerFactory.getLogger(classOf[MyStartedEventListener])

  override def onApplicationEvent(event: RabbitConsumerStarted): Unit =
    LOG.info("RabbitMQ consumer: {} (method: {}) just subscribed to: {}", event.getSource, event.getMethod, event.getQueue)
// end::clazz[]
