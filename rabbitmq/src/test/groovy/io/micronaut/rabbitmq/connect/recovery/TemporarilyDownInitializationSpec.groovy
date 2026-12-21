package io.micronaut.rabbitmq.connect.recovery

import io.micronaut.rabbitmq.connect.SingleRabbitConnectionFactoryConfig
import spock.lang.Specification

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * A connection that is still down is reported up only once an attempt to initialize it succeeded: a caller arriving
 * while an attempt is in progress waits for it, and does not report the connection up if it fails. No broker is needed:
 * the server accepts the connections but never completes the handshake.
 */
class TemporarilyDownInitializationSpec extends Specification {

    ServerSocket server = new ServerSocket(0)
    List<Socket> accepted = new CopyOnWriteArrayList<>()
    CountDownLatch firstAccepted = new CountDownLatch(1)
    ExecutorService executor = Executors.newSingleThreadExecutor()

    void setup() {
        Thread.start {
            try {
                while (true) {
                    accepted.add(server.accept())
                    firstAccepted.countDown()
                }
            } catch (IOException ignored) {
                // the server is closed
            }
        }
    }

    void cleanup() {
        server.close()
        accepted*.close()
        executor.shutdownNow()
    }

    void "a caller arriving while an attempt is in progress does not report the connection up when the attempt fails"() {
        given:
        SingleRabbitConnectionFactoryConfig factory = new SingleRabbitConnectionFactoryConfig()
        factory.host = 'localhost'
        factory.port = server.localPort
        factory.connectionTimeout = 500
        factory.handshakeTimeout = 500
        TemporarilyDownAutorecoveringConnection connection = new TemporarilyDownAutorecoveringConnection(factory, executor)

        when: 'a second caller checks the connection while the first attempt waits for the handshake'
        boolean first = true
        Thread firstCaller = Thread.start { first = connection.check() }
        assert firstAccepted.await(10, TimeUnit.SECONDS)
        boolean second = connection.check()
        firstCaller.join(10_000)

        then: 'neither reports the connection up, as no attempt succeeded'
        !first
        !second
        connection.stillDown
    }
}
