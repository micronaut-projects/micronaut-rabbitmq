package io.micronaut.rabbitmq.connect.recovery

import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection.EventuallyUpListener
import spock.lang.Specification

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The listeners of a connection that is eventually up run one after another in the order they were added, so that a
 * consumer added while a channel initializer is still declaring its queue subscribes only after it did, and a listener
 * added once they all ran is notified at once.
 */
class EventuallyUpListenersSpec extends Specification {

    TemporarilyDownConnection connection = [:] as TemporarilyDownConnection

    void "a listener added while an earlier one runs is notified after it, by the thread that notifies them"() {
        given: 'an initializer that is still declaring its queue when a consumer is added'
        EventuallyUpListeners listeners = new EventuallyUpListeners()
        List<String> events = new CopyOnWriteArrayList<>()
        CountDownLatch declaring = new CountDownLatch(1)
        CountDownLatch declared = new CountDownLatch(1)
        listeners.add(connection, { c ->
            events.add('declaring')
            declaring.countDown()
            assert declared.await(10, TimeUnit.SECONDS)
            events.add('declared')
        } as EventuallyUpListener)

        when: 'the connection comes up, and a consumer is added while the initializer runs'
        Thread notifier = Thread.start { listeners.connectionInitialized(connection) }
        assert declaring.await(10, TimeUnit.SECONDS)
        listeners.add(connection, { c -> events.add('subscribed') } as EventuallyUpListener)

        then: 'the consumer does not subscribe yet'
        events == ['declaring']

        when: 'the initializer has declared the queue'
        declared.countDown()
        notifier.join(10_000)

        then: 'the consumer subscribes after it'
        events == ['declaring', 'declared', 'subscribed']
    }

    void "a listener added once every listener was notified is notified at once, and a removed one is not"() {
        given:
        EventuallyUpListeners listeners = new EventuallyUpListeners()
        List<String> events = new CopyOnWriteArrayList<>()
        EventuallyUpListener removed = { c -> events.add('removed') } as EventuallyUpListener
        listeners.add(connection, { c -> throw new IllegalStateException('testing') } as EventuallyUpListener)
        listeners.add(connection, { c -> events.add('first') } as EventuallyUpListener)
        listeners.add(connection, removed)
        listeners.remove(removed)

        when:
        listeners.connectionInitialized(connection)

        then: 'a failing listener does not keep the next from being notified'
        events == ['first']

        when:
        listeners.add(connection, { c -> events.add('late') } as EventuallyUpListener)

        then:
        events == ['first', 'late']
    }
}
