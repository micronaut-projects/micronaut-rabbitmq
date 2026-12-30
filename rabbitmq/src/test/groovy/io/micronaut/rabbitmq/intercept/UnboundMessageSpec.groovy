package io.micronaut.rabbitmq.intercept

import com.rabbitmq.client.AMQP
import com.rabbitmq.client.Channel
import com.rabbitmq.client.Delivery
import com.rabbitmq.client.Envelope
import io.micronaut.context.ApplicationContext
import io.micronaut.context.annotation.Requires
import io.micronaut.core.io.socket.SocketUtils
import io.micronaut.inject.ExecutableMethod
import io.micronaut.messaging.annotation.MessageHeader
import io.micronaut.rabbitmq.annotation.Queue
import io.micronaut.rabbitmq.annotation.RabbitListener
import io.micronaut.rabbitmq.exception.RabbitListenerException
import io.micronaut.rabbitmq.exception.RabbitListenerExceptionHandler
import spock.lang.AutoCleanup
import spock.lang.Shared
import spock.lang.Specification

import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.locks.Lock
import java.util.concurrent.locks.ReentrantLock

/**
 * A message that cannot be bound to the listener method is rejected, unless the broker acknowledged it as it delivered
 * it: rejecting a settled delivery would close the channel. No broker is needed: the connection stays down.
 */
class UnboundMessageSpec extends Specification {

    @Shared
    @AutoCleanup
    ApplicationContext context = ApplicationContext.run([
            'rabbitmq.host'             : 'localhost',
            'rabbitmq.port'             : SocketUtils.findAvailableTcpPort(),
            'rabbitmq.connectionTimeout': 100,
            'spec.name'                 : 'UnboundMessageSpec'
    ], 'test')

    void "a message that cannot be bound is rejected only when the broker did not acknowledge it as it delivered it"() {
        given:
        UnboundListener listener = context.getBean(UnboundListener)
        ExecutableMethod<?, ?> method = context.getBeanDefinition(UnboundListener).getRequiredMethod('receive', String)
        List<String> settled = new CopyOnWriteArrayList<>()
        Channel channel = [
                basicNack: { long tag, boolean multiple, boolean requeue -> settled.add("nack ${tag}".toString()) },
                basicAck : { long tag, boolean multiple -> settled.add("ack ${tag}".toString()) }
        ] as Channel
        listener.errors.clear()

        when: 'the message lacks the header the method requires'
        handle(handler(method, listener, brokerAutoAck), channel, new Delivery(new Envelope(7L, false, '', 'unbound'),
                new AMQP.BasicProperties(), 'value'.bytes))

        then: 'the failure is the listener\'s to handle, and the message is rejected only if it is not settled'
        listener.errors.size() == 1
        listener.errors[0].message == 'An error occurred binding the message to the method'
        settled == expected

        where:
        brokerAutoAck | expected
        false         | ['nack 7']
        true          | []
    }

    private Object handler(ExecutableMethod<?, ?> method, Object bean, boolean brokerAutoAck) {
        Class<?> type = Class.forName(RabbitMQConsumerAdvice.name + '$MessageHandler')
        Constructor<?> constructor = type.getDeclaredConstructor(RabbitMQConsumerAdvice, ExecutableMethod, Object, boolean, boolean, boolean)
        constructor.accessible = true
        // reQueue: false, skipAckActions: as the advice computes it for a method without an Acknowledgement argument
        return constructor.newInstance(context.getBean(RabbitMQConsumerAdvice), method, bean, false, brokerAutoAck, brokerAutoAck)
    }

    private static void handle(Object handler, Channel channel, Delivery delivery) {
        Method handle = handler.getClass().getDeclaredMethod('handle', Channel, Lock, Delivery)
        handle.accessible = true
        handle.invoke(handler, channel, new ReentrantLock(), delivery)
    }

    @Requires(property = 'spec.name', value = 'UnboundMessageSpec')
    @RabbitListener
    static class UnboundListener implements RabbitListenerExceptionHandler {
        final List<RabbitListenerException> errors = new CopyOnWriteArrayList<>()

        @Queue('unbound')
        void receive(@MessageHeader('required-header') String header) {
        }

        @Override
        void handle(RabbitListenerException exception) {
            errors.add(exception)
        }
    }
}
