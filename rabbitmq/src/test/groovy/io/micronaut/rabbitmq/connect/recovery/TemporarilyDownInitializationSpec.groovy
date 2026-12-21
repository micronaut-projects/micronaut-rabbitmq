package io.micronaut.rabbitmq.connect.recovery

import io.micronaut.rabbitmq.connect.SingleRabbitConnectionFactoryConfig
import spock.lang.Specification
import spock.util.concurrent.PollingConditions

import java.lang.management.ManagementFactory
import java.lang.management.ThreadInfo

import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * A connection that is still down is reported up only once an attempt to initialize it succeeded: a caller arriving
 * while an attempt is in progress waits for it, and does not report the connection up if it fails. No broker is needed:
 * the server holds the handshake of the first attempt open until the test closes it, and closes the others at once.
 */
class TemporarilyDownInitializationSpec extends Specification {

    ServerSocket server = new ServerSocket(0)
    CompletableFuture<Socket> firstAccepted = new CompletableFuture<>()
    ExecutorService executor = Executors.newSingleThreadExecutor()

    void setup() {
        Thread.start {
            try {
                while (true) {
                    Socket socket = server.accept()
                    if (!firstAccepted.complete(socket)) {
                        socket.close()
                    }
                }
            } catch (IOException ignored) {
                // the server is closed
            }
        }
    }

    void cleanup() {
        server.close()
        firstAccepted.getNow(null)?.close()
        executor.shutdownNow()
    }

    void "a caller arriving while an attempt is in progress does not report the connection up when the attempt fails"() {
        given: 'timeouts long enough to be only a safeguard: the test closes the handshake'
        SingleRabbitConnectionFactoryConfig factory = new SingleRabbitConnectionFactoryConfig()
        factory.host = 'localhost'
        factory.port = server.localPort
        factory.connectionTimeout = 10_000
        factory.handshakeTimeout = 10_000
        TemporarilyDownAutorecoveringConnection connection = new TemporarilyDownAutorecoveringConnection(factory, executor)

        when: 'the first attempt waits for the handshake, which the server holds open'
        CompletableFuture<Boolean> first = CompletableFuture.supplyAsync { connection.check() }
        Socket handshake = firstAccepted.get(10, TimeUnit.SECONDS)

        then: 'the connection is still down while the attempt is in progress'
        connection.stillDown

        when: 'a second caller checks the connection, and waits for the attempt in progress'
        CompletableFuture<Boolean> second = new CompletableFuture<>()
        Thread secondCaller = Thread.start { second.complete(connection.check()) }
        Object initializationLock = connection.@initialized
        new PollingConditions(timeout: 10).eventually {
            ThreadInfo info = ManagementFactory.threadMXBean.getThreadInfo(secondCaller.id)
            assert info?.lockInfo?.identityHashCode == System.identityHashCode(initializationLock)
        }

        and: 'the attempt in progress fails'
        handshake.close()

        then: 'neither reports the connection up, as no attempt succeeded'
        !first.get(10, TimeUnit.SECONDS)
        !second.get(10, TimeUnit.SECONDS)
        connection.stillDown
    }
}
