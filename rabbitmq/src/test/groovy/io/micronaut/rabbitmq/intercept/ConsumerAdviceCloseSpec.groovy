package io.micronaut.rabbitmq.intercept

import io.micronaut.context.ApplicationContext
import io.micronaut.core.io.socket.SocketUtils
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection.EventuallyUpListener
import spock.lang.Specification

import java.util.concurrent.CopyOnWriteArrayList

/**
 * A consumer advice that closes while it installs the listener that registers its consumers once a connection that is
 * still down is up removes that listener: a connection that stays down never keeps a closed advice. No broker is
 * needed: the connection of the context stays down too.
 */
class ConsumerAdviceCloseSpec extends Specification {

    ApplicationContext applicationContext

    void setup() {
        applicationContext = ApplicationContext.run([
                'rabbitmq.host'             : 'localhost',
                'rabbitmq.port'             : SocketUtils.findAvailableTcpPort(),
                'rabbitmq.connectionTimeout': 100,
                'spec.name'                 : 'ConsumerAdviceCloseSpec'
        ], 'test')
    }

    void cleanup() {
        applicationContext?.close()
    }

    void "closing the advice while it installs a listener on a connection that is still down removes the listener"() {
        given:
        RabbitMQConsumerAdvice advice = applicationContext.getBean(RabbitMQConsumerAdvice)
        List<EventuallyUpListener> listeners = new CopyOnWriteArrayList<>()
        Thread closer = null
        TemporarilyDownConnection connection = [
                addEventuallyUpListener   : { EventuallyUpListener listener ->
                    listeners.add(listener)
                    // the advice closes as the listener is installed, before the action that removes it is recorded
                    closer = Thread.start { advice.close() }
                    closer.join(500)
                },
                removeEventuallyUpListener: { EventuallyUpListener listener -> listeners.remove(listener) }
        ] as TemporarilyDownConnection
        EventuallyUpListener listener = { c -> } as EventuallyUpListener

        when:
        advice.registerWhenUp(connection, listener)
        closer.join()

        then: 'the close waited for the listener to be installed, then removed it'
        listeners.isEmpty()
    }

    void "a closed advice installs no listener on a connection that is still down"() {
        given:
        RabbitMQConsumerAdvice advice = applicationContext.getBean(RabbitMQConsumerAdvice)
        List<EventuallyUpListener> listeners = new CopyOnWriteArrayList<>()
        TemporarilyDownConnection connection = [
                addEventuallyUpListener   : { EventuallyUpListener listener -> listeners.add(listener) },
                removeEventuallyUpListener: { EventuallyUpListener listener -> listeners.remove(listener) }
        ] as TemporarilyDownConnection

        when:
        advice.close()
        advice.registerWhenUp(connection, { c -> } as EventuallyUpListener)

        then:
        listeners.isEmpty()
    }
}
