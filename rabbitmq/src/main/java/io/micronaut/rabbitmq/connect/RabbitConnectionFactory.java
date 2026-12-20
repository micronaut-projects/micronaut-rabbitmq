/*
 * Copyright 2017-2026 original authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.micronaut.rabbitmq.connect;

import com.rabbitmq.client.Address;
import com.rabbitmq.client.Connection;
import io.micronaut.context.BeanDependencyResolver;
import io.micronaut.context.annotation.EachBean;
import io.micronaut.context.annotation.Factory;
import io.micronaut.context.annotation.Retain;
import io.micronaut.context.event.BeanPreDestroyEvent;
import io.micronaut.context.event.BeanPreDestroyEventListener;
import io.micronaut.context.exceptions.BeanInstantiationException;
import org.jspecify.annotations.NonNull;
import io.micronaut.inject.qualifiers.Qualifiers;
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnectionManager;
import io.micronaut.scheduling.executor.ExecutorConfiguration;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeoutException;

/**
 * A factory for creating a connection to RabbitMQ.
 *
 * @author James Kleeh
 * @since 1.1.0
 */
@Factory
public class RabbitConnectionFactory implements BeanPreDestroyEventListener<ExecutorService> {
    /**
     * The prefix of the metrics configuration: a connection records its metrics through the collector it was created
     * with, so that a change of whether, or how, they are collected, such as the RabbitMQ metrics binder being enabled,
     * releases the connection development mode retains.
     */
    static final String METRICS_PREFIX = "micronaut.metrics";

    private static final Logger LOG = LoggerFactory.getLogger(RabbitConnectionFactory.class);
    private final ConcurrentLinkedQueue<ActiveConnection> activeConnections = new ConcurrentLinkedQueue<>();

    /**
     * Creates the connection. Development mode retains it across a restart, with the consumer executor service it
     * dispatches on, until the configuration of either, or the metrics configuration, changes: the consumers of the
     * stopped generation are cancelled as it stops, and the next generation consumes on the same connection.
     *
     * @param connectionFactory The factory to create the connection
     * @param temporarilyDownConnectionManager The temporarily down connection manager
     * @param dependencies Resolves the executor service the configuration names, as a dependency of the connection
     * @return The connection
     * @since 5.2.0
     */
    @Singleton
    @EachBean(RabbitConnectionFactoryConfig.class)
    @Retain(invalidatedBy = {SingleRabbitConnectionFactoryConfig.PREFIX, ExecutorConfiguration.PREFIX, METRICS_PREFIX})
    Connection connection(RabbitConnectionFactoryConfig connectionFactory,
                          TemporarilyDownConnectionManager temporarilyDownConnectionManager,
                          BeanDependencyResolver dependencies) {
        try {
            ExecutorService executorService = dependencies.getBean(ExecutorService.class, Qualifiers.byName(connectionFactory.getConsumerExecutor()));
            Connection connection = newConnection(connectionFactory, temporarilyDownConnectionManager, executorService);
            activeConnections.add(new ActiveConnection(connection, connectionFactory, executorService));
            return connection;
        } catch (IOException | TimeoutException e) {
            throw new BeanInstantiationException("Error creating connection to RabbitMQ", e);
        }
    }

    private Connection newConnection(RabbitConnectionFactoryConfig factory, TemporarilyDownConnectionManager temporarilyDownConnectionManager, ExecutorService executorService) throws IOException, TimeoutException {
        Optional<List<Address>> addresses = factory.getAddresses();
        try {
            if (addresses.isPresent()) {
                return factory.newConnection(executorService, addresses.get());
            }
            return factory.newConnection(executorService);
        } catch (ConnectException | SocketTimeoutException e) {
            // Check if automatic recovery is enabled
            if (factory.isAutomaticRecoveryEnabled()) {
                // Create a "temporarily down" connection that may be up eventually
                return temporarilyDownConnectionManager.newConnection(factory, executorService);
            }
            throw e;
        }
    }

    /**
     * Closes active connections.
     */
    @PreDestroy
    void shutdownConnections() {
        try {
            activeConnections.forEach(ActiveConnection::tryClose);
        } finally {
            this.activeConnections.clear();
        }
    }

    /**
     * Closes active connections associated with the {@link ExecutorService} prior to its removal.
     *
     * @param event The bean created event
     * @return The unmodified {@link ExecutorService} bean
     */
    @Override
    @NonNull
    public ExecutorService onPreDestroy(@NonNull BeanPreDestroyEvent<ExecutorService> event) {
        activeConnections.stream().filter(activeConnection ->
            activeConnection.executorService() == event.getBean()).forEach(ActiveConnection::tryClose);
        activeConnections.removeIf(activeConnection -> !activeConnection.connection().isOpen());
        return event.getBean();
    }

    private record ActiveConnection(Connection connection,
                                    RabbitConnectionFactoryConfig connectionFactory, ExecutorService executorService) {

        private void tryClose() {
            Connection connection = connection();
            if (connection.isOpen()) {
                try {
                    connection.close(connectionFactory().getShutdownTimeout());
                } catch (Exception e) {
                    LOG.warn("Error closing RabbitMQ connection: " + e.getMessage(), e);
                }
            }
        }
    }
}
