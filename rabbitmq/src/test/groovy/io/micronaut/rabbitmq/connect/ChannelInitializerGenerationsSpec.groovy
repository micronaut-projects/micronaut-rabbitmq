package io.micronaut.rabbitmq.connect

import com.rabbitmq.client.Channel
import io.micronaut.context.ApplicationContext
import io.micronaut.context.event.BeanCreatedEvent
import io.micronaut.core.type.Argument
import io.micronaut.inject.BeanDefinition
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection.EventuallyUpListener
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownIOException
import spock.lang.Specification

import java.util.concurrent.CopyOnWriteArrayList

/**
 * A connection that is still down outlives the context that created it, as one development mode retains across a
 * restart does, and the next context initializes the same pool again: once the broker is up, only the initializers of
 * the context that is still open run, as the closed one removed its listeners.
 */
class ChannelInitializerGenerationsSpec extends Specification {

    void "a pool whose connection is still down is initialized, when the broker is up, by the initializers of the open context only"() {
        given: 'a connection that is still down, shared by two generations of the context'
        List<EventuallyUpListener> listeners = new CopyOnWriteArrayList<>()
        TemporarilyDownConnection connection = [
                addEventuallyUpListener   : { EventuallyUpListener listener -> listeners.add(listener) },
                removeEventuallyUpListener: { EventuallyUpListener listener -> listeners.remove(listener) }
        ] as TemporarilyDownConnection
        boolean up = false
        Channel channel = [:] as Channel
        ChannelPool pool = [
                getChannel   : { ->
                    if (!up) {
                        throw new TemporarilyDownIOException(connection, null)
                    }
                    channel
                },
                returnChannel: { Channel c -> },
                getName      : { -> 'default' }
        ] as ChannelPool
        List<String> initialized = new CopyOnWriteArrayList<>()
        ApplicationContext first = ApplicationContext.run()
        ApplicationContext second = ApplicationContext.run()

        when: 'the first generation creates the pool, then a legacy and a newer initializer of the second adopt it'
        ChannelInitializer.initialize(created(first, pool), initializer('first', initialized))
        ChannelInitializer.initialize(created(second, pool), legacyInitializer('second legacy', initialized))
        ChannelInitializer.initialize(created(second, pool), initializer('second', initialized))

        then:
        listeners.size() == 3

        when: 'the first generation closes while the broker is still down'
        first.close()

        then: 'its listener is removed'
        listeners.size() == 2

        when: 'the broker is up'
        up = true
        listeners.each { it.onConnectionInitialized(connection) }

        then: 'only the initializers of the open context ran'
        initialized == ['second legacy', 'second']

        when: 'the second generation closes'
        second.close()

        then:
        listeners.isEmpty()
    }

    void "a listener the connection took before the context closed does not initialize the pool after it closed"() {
        given:
        List<EventuallyUpListener> listeners = new CopyOnWriteArrayList<>()
        TemporarilyDownConnection connection = [
                addEventuallyUpListener   : { EventuallyUpListener listener -> listeners.add(listener) },
                removeEventuallyUpListener: { EventuallyUpListener listener -> listeners.remove(listener) }
        ] as TemporarilyDownConnection
        List<String> initialized = new CopyOnWriteArrayList<>()
        ApplicationContext context = ApplicationContext.run()
        ChannelPoolInitializers initializers = context.getBean(ChannelPoolInitializers)
        initializers.initializeWhenUp(connection, { c -> initialized.add('closed') } as EventuallyUpListener)

        when: 'the connection comes up and takes its listeners, as the context closes'
        List<EventuallyUpListener> notified = new ArrayList<>(listeners)
        listeners.clear()
        context.close()
        notified.each { it.onConnectionInitialized(connection) }

        then:
        initialized.isEmpty()
    }

    void "a closed context installs no listener on a connection that is still down"() {
        given:
        List<EventuallyUpListener> listeners = new CopyOnWriteArrayList<>()
        TemporarilyDownConnection connection = [
                addEventuallyUpListener   : { EventuallyUpListener listener -> listeners.add(listener) },
                removeEventuallyUpListener: { EventuallyUpListener listener -> listeners.remove(listener) }
        ] as TemporarilyDownConnection
        ApplicationContext context = ApplicationContext.run()
        ChannelPoolInitializers initializers = context.getBean(ChannelPoolInitializers)

        when:
        initializers.close()
        initializers.initializeWhenUp(connection, { c -> } as EventuallyUpListener)

        then:
        listeners.isEmpty()

        cleanup:
        context.close()
    }

    private static BeanCreatedEvent<ChannelPool> created(ApplicationContext context, ChannelPool pool) {
        return new BeanCreatedEvent<ChannelPool>(context, [:] as BeanDefinition<ChannelPool>, null, Argument.of(ChannelPool), pool)
    }

    private static ChannelPoolInitializer initializer(String name, List<String> initialized) {
        return { Channel channel, String pool -> initialized.add(name) } as ChannelPoolInitializer
    }

    private static ChannelInitializer legacyInitializer(String name, List<String> initialized) {
        return new ChannelInitializer() {
            @Override
            void initialize(Channel channel, String pool) throws IOException {
                initialized.add(name)
            }
        }
    }
}
