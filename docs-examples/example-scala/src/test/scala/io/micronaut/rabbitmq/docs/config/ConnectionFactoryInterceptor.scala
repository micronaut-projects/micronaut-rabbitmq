package io.micronaut.rabbitmq.docs.config

import com.rabbitmq.client.ConnectionFactory
import com.rabbitmq.client.impl.DefaultCredentialsProvider
import io.micronaut.context.event.{BeanCreatedEvent, BeanCreatedEventListener}
import jakarta.inject.Singleton

@Singleton
class ConnectionFactoryInterceptor extends BeanCreatedEventListener[ConnectionFactory]:

  override def onCreated(event: BeanCreatedEvent[ConnectionFactory]): ConnectionFactory =
    val connectionFactory = event.getBean
    connectionFactory.setCredentialsProvider(DefaultCredentialsProvider("guest", "guest"))
    connectionFactory
