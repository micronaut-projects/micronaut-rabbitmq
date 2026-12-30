/*
 * Copyright 2017-2020 original authors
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
package io.micronaut.rabbitmq.intercept;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.AlreadyClosedException;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Delivery;
import com.rabbitmq.client.Envelope;
import com.rabbitmq.client.RecoverableChannel;
import com.rabbitmq.client.ShutdownSignalException;
import io.micronaut.context.BeanContext;
import io.micronaut.context.event.ApplicationEventPublisher;
import io.micronaut.context.processor.ExecutableMethodProcessor;
import io.micronaut.core.annotation.AnnotationValue;
import io.micronaut.core.bind.BoundExecutable;
import io.micronaut.core.bind.DefaultExecutableBinder;
import io.micronaut.core.convert.ConversionService;
import io.micronaut.core.type.Argument;
import io.micronaut.core.type.ReturnType;
import io.micronaut.core.util.StringUtils;
import io.micronaut.inject.BeanDefinition;
import io.micronaut.inject.ExecutableMethod;
import io.micronaut.inject.qualifiers.Qualifiers;
import io.micronaut.messaging.Acknowledgement;
import io.micronaut.messaging.exceptions.MessageAcknowledgementException;
import io.micronaut.messaging.exceptions.MessageListenerException;
import io.micronaut.rabbitmq.annotation.Queue;
import io.micronaut.rabbitmq.annotation.RabbitConnection;
import io.micronaut.rabbitmq.annotation.RabbitProperty;
import io.micronaut.rabbitmq.bind.AcknowledgmentAction;
import io.micronaut.rabbitmq.bind.RabbitBinderRegistry;
import io.micronaut.rabbitmq.bind.RabbitConsumerState;
import io.micronaut.rabbitmq.bind.RabbitMessageCloseable;
import io.micronaut.rabbitmq.connect.ChannelPool;
import io.micronaut.rabbitmq.connect.RabbitConnectionFactoryConfig;
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection;
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection.EventuallyUpListener;
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownException;
import io.micronaut.rabbitmq.event.RabbitConsumerStarted;
import io.micronaut.rabbitmq.event.RabbitConsumerStarting;
import io.micronaut.rabbitmq.exception.RabbitListenerException;
import io.micronaut.rabbitmq.exception.RabbitListenerExceptionHandler;
import io.micronaut.rabbitmq.serdes.RabbitMessageSerDes;
import io.micronaut.rabbitmq.serdes.RabbitMessageSerDesRegistry;
import io.micronaut.runtime.graceful.GracefulShutdownCapable;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

/**
 * An {@link ExecutableMethodProcessor} that will process all beans annotated
 * with {@link io.micronaut.rabbitmq.annotation.RabbitListener} and create and subscribe the relevant methods
 * as consumers to RabbitMQ queues.
 *
 * @author James Kleeh
 * @since 1.1.0
 */
@Singleton
public class RabbitMQConsumerAdvice implements ExecutableMethodProcessor<Queue>, AutoCloseable, GracefulShutdownCapable {

    private static final Logger LOG = LoggerFactory.getLogger(RabbitMQConsumerAdvice.class);

    private final BeanContext beanContext;
    private final ApplicationEventPublisher<RabbitConsumerStarting> startingEventPublisher;
    private final ApplicationEventPublisher<RabbitConsumerStarted> startedEventPublisher;
    private final RabbitBinderRegistry binderRegistry;
    private final RabbitListenerExceptionHandler exceptionHandler;
    private final RabbitMessageSerDesRegistry serDesRegistry;
    private final ConversionService conversionService;
    private final Map<String, ChannelPool> channelPools;
    private final List<RecoverableConsumerWrapper> consumers = new CopyOnWriteArrayList<>();
    private final List<Runnable> pendingRegistrations = new CopyOnWriteArrayList<>();
    private final Object registration = new Object();
    private boolean closed;

    /**
     * Default constructor.
     *
     * @param beanContext       The bean context
     * @param binderRegistry    The registry to bind arguments to the method
     * @param startingPublisher The RabbitConsumerStarting event publisher
     * @param startedPublisher  The RabbitConsumerStarted event publisher
     * @param exceptionHandler  The exception handler to use if the consumer isn't a handler
     * @param serDesRegistry    The serialization/deserialization registry
     * @param conversionService The service to convert consume argument values
     * @param channelPools      The channel pools to retrieve channels
     * @since 4.1.0
     */
    public RabbitMQConsumerAdvice(BeanContext beanContext,
                                  ApplicationEventPublisher<RabbitConsumerStarting> startingPublisher,
                                  ApplicationEventPublisher<RabbitConsumerStarted> startedPublisher,
                                  RabbitBinderRegistry binderRegistry,
                                  RabbitListenerExceptionHandler exceptionHandler,
                                  RabbitMessageSerDesRegistry serDesRegistry,
                                  ConversionService conversionService,
                                  List<ChannelPool> channelPools) {
        this.beanContext = beanContext;
        this.startingEventPublisher = startingPublisher;
        this.startedEventPublisher = startedPublisher;
        this.binderRegistry = binderRegistry;
        this.exceptionHandler = exceptionHandler;
        this.serDesRegistry = serDesRegistry;
        this.conversionService = conversionService;
        this.channelPools = new HashMap<>(channelPools.size());
        for (ChannelPool cp: channelPools) {
            this.channelPools.put(cp.getName(), cp);
        }
    }

    @Override
    public <B> void process(BeanDefinition<B> beanDefinition, ExecutableMethod<B, ?> method) {

        AnnotationValue<Queue> queueAnn = method.getAnnotation(Queue.class);

        if (queueAnn != null) {
            String queue = queueAnn.getRequiredValue(String.class);

            String methodTag = method.getDeclaringType().getSimpleName() + '#' + method;

            boolean reQueue = queueAnn.getRequiredValue("reQueue", boolean.class);
            boolean exclusive = queueAnn.getRequiredValue("exclusive", boolean.class);

            boolean hasAcknowledgementArg = Arrays.stream(method.getArguments())
                    .anyMatch(arg -> Acknowledgement.class.isAssignableFrom(arg.getType()));

            boolean autoAcknowledgment = !hasAcknowledgementArg && queueAnn.getRequiredValue("autoAcknowledgment", boolean.class);

            boolean skipAckActions = autoAcknowledgment || hasAcknowledgementArg;

            OptionalInt optionalInt = queueAnn.intValue("prefetch");
            Integer prefetch = optionalInt.isPresent() ? optionalInt.getAsInt() : null;

            int numberOfConsumers = queueAnn.intValue("numberOfConsumers").orElse(1);

            ChannelPool channelPool = getChannelPool(method);
            ExecutorService executorService = getExecutorService(method);
            Executor completionExecutor = executorService != null ? executorService : getConsumerExecutor(method);

            Map<String, Object> arguments = retrieveArguments(method);
            Object bean = getExecutableMethodBean(beanDefinition, method);

            DeliverCallback deliverCallback = new MessageHandler(method, bean, reQueue, skipAckActions, autoAcknowledgment);

            final EventuallyUpListener registerConsumersAndPublishEvent = c -> registerConsumers(numberOfConsumers, idx -> {
                String consumerTag = methodTag + "[" + idx + "]";
                LOG.debug("Registering a consumer to queue [{}] with client tag [{}]", queue, consumerTag);
                return new RecoverableConsumerWrapper(queue, consumerTag, executorService, completionExecutor,
                        exclusive, arguments, channelPool, prefetch, deliverCallback, autoAcknowledgment);
            }, () -> startedEventPublisher.publishEvent(new RabbitConsumerStarted(bean, method.getMethodName(), queue)));

            try {
                startingEventPublisher.publishEvent(new RabbitConsumerStarting(bean, method.getMethodName(), queue));
                registerConsumersAndPublishEvent.onConnectionInitialized(null);
            } catch (Throwable e) {
                handleException(new RabbitListenerException("An error occurred subscribing to a queue", e, bean, null));
                // Check if the connection is just temporarily down
                if (e instanceof TemporarilyDownException temp) {
                    // We will try to register consumers again when it's eventually up
                    registerWhenUp(temp.getConnection(), registerConsumersAndPublishEvent);
                }
            }
        }
    }

    /**
     * Registers the consumers of a queue once the connection is eventually up, unless this advice is closed. The
     * listener is installed, and the action that removes it recorded, under the lock {@link #close()} takes to close
     * this advice, so that a close removes every listener installed: a connection that stays down never keeps a
     * closed advice.
     *
     * @param connection The connection that is still down
     * @param listener   Registers the consumers, once it is up
     */
    private void registerWhenUp(TemporarilyDownConnection connection, EventuallyUpListener listener) {
        synchronized (registration) {
            if (closed) {
                return;
            }
            connection.addEventuallyUpListener(listener);
            pendingRegistrations.add(() -> connection.removeEventuallyUpListener(listener));
        }
    }

    /**
     * Registers the consumers of a queue, then tells they started, unless this advice is closed: a connection that
     * comes up as this advice closes registers nothing for it.
     *
     * @param numberOfConsumers The number of consumers
     * @param consumer          Creates the consumer of the given index
     * @param started           Tells the consumers started, once they are registered
     * @throws IOException if a consumer cannot subscribe to the queue
     */
    private void registerConsumers(int numberOfConsumers, ConsumerFactory consumer, Runnable started) throws IOException {
        synchronized (registration) {
            if (closed) {
                return;
            }
            for (int idx = 0; idx < numberOfConsumers; idx++) {
                consumers.add(consumer.create(idx));
            }
        }
        started.run();
    }

    private ChannelPool getChannelPool(ExecutableMethod<?, ?> method) {
        String connection = method.stringValue(RabbitConnection.class, "connection")
                .orElse(RabbitConnection.DEFAULT_CONNECTION);

        return Optional.ofNullable(channelPools.get(connection))
                .orElseThrow(() -> new MessageListenerException(
                        String.format("Failed to find a channel pool named [%s] to register a listener", connection)));
    }

    private static void setChannelPrefetch(Integer prefetch, Channel channel) {
        try {
            if (prefetch != null) {
                channel.basicQos(prefetch);
            }
        } catch (IOException e) {
            throw new MessageListenerException(String.format("Failed to set a prefetch count of [%s] on the channel",
                    prefetch), e);
        }
    }

    private Map<String, Object> retrieveArguments(ExecutableMethod<?, ?> method) {
        Map<String, Object> arguments = new HashMap<>();

        List<AnnotationValue<RabbitProperty>> propertyAnnotations = method.getAnnotationValuesByType(RabbitProperty.class);
        Collections.reverse(propertyAnnotations); //set the values in the class first so methods can override
        propertyAnnotations.forEach((prop) -> {
            String name = prop.getRequiredValue("name", String.class);
            String value = prop.stringValue().orElse(null);
            Class<?> type = prop.get("type", Class.class).orElse(null);

            if (StringUtils.isNotEmpty(name) && StringUtils.isNotEmpty(value)) {
                if (type != null && type != Void.class) {
                    Optional<?> converted = conversionService.convert(value, type);
                    if (converted.isPresent()) {
                        arguments.put(name, converted.get());
                    } else {
                        throw new MessageListenerException(String.format("Could not convert the argument [%s] to the required type [%s]", name, type));
                    }
                } else {
                    arguments.put(name, value);
                }
            }
        });
        return arguments;
    }

    private Object getExecutableMethodBean(BeanDefinition<?> beanDefinition, ExecutableMethod<?, ?> method) {
        io.micronaut.context.Qualifier<Object> qualifier = beanDefinition
                .getAnnotationNameByStereotype("javax.inject.Qualifier")
                .map(type -> Qualifiers.byAnnotation(beanDefinition, type))
                .orElse(null);

        Class<Object> beanType = (Class<Object>) beanDefinition.getBeanType();
        Object bean = beanContext.findBean(beanType, qualifier).orElseThrow(() -> new MessageListenerException("Could not find the bean to execute the method " + method));
        return bean;
    }

    private ExecutorService getExecutorService(ExecutableMethod<?, ?> method) {
        String executor = method.stringValue(RabbitConnection.class, "executor").orElse(null);
        if (executor != null) {
            return beanContext.findBean(ExecutorService.class, Qualifiers.byName(executor))
                    .orElseThrow(() -> new MessageListenerException(String.format("Could not find the executor service [%s] specified for the method [%s]", executor, method)));
        }
        return null;
    }

    /**
     * Finds the executor that the connection runs its consumers with.
     *
     * @param method The listener method
     * @return The executor, or one that starts a thread for each task if the connection is not a configured one
     */
    private Executor getConsumerExecutor(ExecutableMethod<?, ?> method) {
        String connection = method.stringValue(RabbitConnection.class, "connection")
                .orElse(RabbitConnection.DEFAULT_CONNECTION);
        return beanContext.findBean(RabbitConnectionFactoryConfig.class, Qualifiers.byName(connection))
                .flatMap(config -> beanContext.findBean(ExecutorService.class, Qualifiers.byName(config.getConsumerExecutor())))
                .<Executor>map(executor -> executor)
                .orElse(Thread::startVirtualThread);
    }

    /**
     * Cancels every consumer at once, so the broker stops delivering, and completes once all in-flight deliveries
     * have been handled. Channels are returned to their pool by {@link #close()}.
     *
     * @return A future that completes when no delivery is being handled any more
     * @since 5.1.1
     */
    @Override
    public CompletionStage<?> shutdownGracefully() {
        List<RecoverableConsumerWrapper> toStop = List.copyOf(consumers);
        toStop.forEach(RecoverableConsumerWrapper::stopConsuming);
        return CompletableFuture.allOf(toStop.stream()
                .map(consumer -> consumer.drained)
                .toArray(CompletableFuture[]::new));
    }

    /**
     * Cancels every consumer at once and waits until all in-flight deliveries have been handled. Consumers stay
     * registered and their channels are returned to the pool by {@link #close()}.
     *
     * @throws InterruptedException if interrupted while waiting
     * @throws ExecutionException never, the drain does not complete exceptionally
     * @see RabbitMQConsumerShutdownListener
     */
    void stopConsumers() throws InterruptedException, ExecutionException {
        shutdownGracefully().toCompletableFuture().get();
    }

    /**
     * Reports the deliveries still being handled by the listeners.
     *
     * @return The number of deliveries currently being handled
     * @since 5.1.1
     */
    @Override
    public OptionalLong reportActiveTasks() {
        return OptionalLong.of(consumers.stream()
                .mapToLong(consumer -> consumer.handlingDeliveryCount.get())
                .sum());
    }

    @PreDestroy
    @Override
    public void close() throws Exception {
        synchronized (registration) {
            closed = true;
        }
        // a connection that is still down, and outlives this advice, does not register its consumers when it is up
        pendingRegistrations.forEach(Runnable::run);
        pendingRegistrations.clear();
        consumers.forEach(RecoverableConsumerWrapper::cancel);
    }

    private void handleException(RabbitListenerException exception) {
        Object bean = exception.getListener();
        if (bean instanceof RabbitListenerExceptionHandler) {
            ((RabbitListenerExceptionHandler) bean).handle(exception);
        } else {
            exceptionHandler.handle(exception);
        }
    }

    /**
     * What is left to do for a message once the stage of an asynchronous listener is complete.
     */
    @FunctionalInterface
    private interface Settlement {
        /**
         * @param connectionLost Whether the connection the message was delivered on was lost meanwhile, so that the
         *                       broker delivers a message again that is not acknowledged
         */
        void settle(boolean connectionLost);
    }

    /**
     * The messages that wait for an asynchronous listener to be done with the one it handles.
     */
    private static final class WaitingMessages {
        private final Deque<WaitingMessage> messages = new ArrayDeque<>();
        private boolean handling;
    }

    /**
     * A message that waits.
     *
     * @param consumer The consumer it was delivered to
     * @param handle   Handles it
     */
    private record WaitingMessage(com.rabbitmq.client.Consumer consumer, Runnable handle) {
    }

    /**
     * Callback interface to be notified when a message is delivered.
     */
    private interface DeliverCallback {
        /**
         * Inspired by {@link com.rabbitmq.client.DeliverCallback#handle(String, Delivery)}.
         *
         * @param channel    that is used to register the consumer for this callback
         * @param publishing held to publish on the channel, which the client allows one thread at a time
         * @param message    the delivered message
         * @return {@code null} once the message is handled, or for an asynchronous listener what is left to do when it
         *         is done, which can block
         */
        @Nullable CompletableFuture<Settlement> handle(Channel channel, Lock publishing, Delivery message);

        /**
         * @return Whether the listener is declared to be asynchronous
         */
        boolean isAsync();
    }

    /**
     * Handles the messages delivered to the consumers of a listener method: binds the message to the arguments of the
     * method, invokes it, publishes its result to the queue the message replies to, if any, and acknowledges the
     * message. One handler serves every consumer of the method.
     */
    private final class MessageHandler implements DeliverCallback {

        private final ExecutableMethod<?, ?> method;
        private final Object bean;
        private final boolean reQueue;
        private final boolean skipAckActions;
        private final boolean brokerAutoAck;
        private final @Nullable Argument<?> resultType;
        private final boolean isVoid;
        private final DefaultExecutableBinder<RabbitConsumerState> binder = new DefaultExecutableBinder<>();

        /**
         * @param method         The listener method
         * @param bean           The bean the method is invoked on
         * @param reQueue        Whether a message that is rejected is requeued
         * @param skipAckActions Whether the message is acknowledged automatically, or by the method
         * @param brokerAutoAck  Whether the broker acknowledges the message as it delivers it, so that it is never
         *                       acknowledged nor rejected here
         */
        MessageHandler(ExecutableMethod<?, ?> method, Object bean, boolean reQueue, boolean skipAckActions, boolean brokerAutoAck) {
            this.method = method;
            this.bean = bean;
            this.reQueue = reQueue;
            this.skipAckActions = skipAckActions;
            this.brokerAutoAck = brokerAutoAck;
            ReturnType<?> returnType = method.getReturnType();
            this.resultType = ListenerResults.resultType(returnType);
            this.isVoid = returnType.isAsync() ? resultType != null && resultType.getType() == Void.class : returnType.isVoid();
        }

        @Override
        public boolean isAsync() {
            return method.getReturnType().isAsync();
        }

        @Override
        @SuppressWarnings("java:S1181") // Any failure of the listener is handled as the listener's
        public @Nullable CompletableFuture<Settlement> handle(Channel channel, Lock publishing, Delivery message) {
            final RabbitConsumerState state = new RabbitConsumerState(message.getEnvelope(),
                    message.getProperties(), message.getBody(), channel);

            BoundExecutable boundExecutable = bind(state);
            if (boundExecutable == null) {
                if (!brokerAutoAck) {
                    // a message the broker acknowledged as it delivered it is settled: rejecting it would close the channel
                    reject(state);
                }
                return null;
            }
            Object returnedValue = null;
            Throwable failure = null;
            try {
                returnedValue = boundExecutable.invoke(bean);
                if (isAsync() && returnedValue instanceof CompletionStage<?> stage) {
                    CompletableFuture<Settlement> settlement = new CompletableFuture<>();
                    stage.whenComplete((value, error) -> settlement.complete(
                            connectionLost -> settle(channel, publishing, message, state, connectionLost, value, error instanceof CompletionException && error.getCause() != null ? error.getCause() : error)));
                    return settlement;
                }
            } catch (Throwable e) {
                failure = e;
            }
            settle(channel, publishing, message, state, false, returnedValue, failure);
            return null;
        }

        /**
         * Rejects a message that cannot be bound to the method, which closing it does.
         *
         * @param state The message
         */
        private void reject(RabbitConsumerState state) {
            try (RabbitMessageCloseable closeable = new RabbitMessageCloseable(state, false, reQueue)) {
                closeable.withAcknowledgmentAction(AcknowledgmentAction.NACK);
            } catch (MessageAcknowledgementException e) {
                handleException(new RabbitListenerException(e.getMessage(), e, bean, state));
            }
        }

        /**
         * Binds the message to the arguments of the method.
         *
         * @param state The message
         * @return The method bound to the message, or {@code null} when it cannot be bound, which is handled
         */
        @SuppressWarnings("java:S1181") // Any failure to bind is handled as the listener's
        private @Nullable BoundExecutable bind(RabbitConsumerState state) {
            try {
                return binder.bind(method, binderRegistry, state);
            } catch (Throwable e) {
                handleException(new RabbitListenerException("An error occurred binding the message to the method",
                        e, bean, state));
                return null;
            }
        }

        /**
         * Replies with the result of the method and acknowledges the message, unless it is acknowledged otherwise. A
         * failure of the method, or to reply, is handled as the listener's and rejects the message.
         *
         * @param channel       The channel the message was delivered on
         * @param publishing    Held to publish on the channel
         * @param message       The message
         * @param state         The message, as the method is bound to it
         * @param connectionLost Whether the message was delivered on a connection that is lost
         * @param returnedValue The result of the method
         * @param failure       The failure of the method, if it failed
         */
        @SuppressWarnings("java:S1181") // Any failure of the listener is handled as the listener's
        private void settle(Channel channel, Lock publishing, Delivery message, RabbitConsumerState state, boolean connectionLost,
                            @Nullable Object returnedValue, @Nullable Throwable failure) {
            try (RabbitMessageCloseable closeable = new RabbitMessageCloseable(state, false, reQueue)
                    .withAcknowledgmentAction(skipAckActions || connectionLost ? AcknowledgmentAction.NONE : AcknowledgmentAction.NACK)) {
                if (failure != null) {
                    throw failure;
                }
                if (!connectionLost || skipAckActions) {
                    // otherwise the message is delivered again, and the reply to it is the one to send. One that the
                    // method acknowledges itself may be acknowledged by now, and is then not delivered again
                    reply(channel, publishing, message, state, returnedValue);
                }

                if (!skipAckActions && !connectionLost) {
                    closeable.withAcknowledgmentAction(AcknowledgmentAction.ACK);
                }
            } catch (MessageAcknowledgementException e) {
                handleException(new RabbitListenerException(e.getMessage(), e, bean, state));
            } catch (RabbitListenerException e) {
                handleException(e);
            } catch (Throwable e) {
                handleException(new RabbitListenerException("An error occurred executing the listener",
                        e, bean, state));
            }
        }

        /**
         * Publishes the result of the method to the queue the message replies to, if the method returns one and the
         * message replies to a queue.
         *
         * @param channel       The channel the message was delivered on
         * @param publishing    Held to publish on the channel
         * @param message       The message
         * @param state         The message, as the method is bound to it
         * @param returnedValue The result of the method
         * @throws IOException if the reply cannot be published
         */
        private void reply(Channel channel, Lock publishing, Delivery message, RabbitConsumerState state, @Nullable Object returnedValue) throws IOException {
            String replyTo = message.getProperties().getReplyTo();
            if (isVoid || StringUtils.isEmpty(replyTo)) {
                return;
            }
            MutableBasicProperties replyProps = new MutableBasicProperties();
            replyProps.setCorrelationId(message.getProperties().getCorrelationId());

            byte[] converted = returnedValue == null ? null : serialize(returnedValue, replyProps, state);

            publishing.lock();
            try {
                channel.basicPublish("", replyTo, replyProps.toBasicProperties(), converted);
            } finally {
                publishing.unlock();
            }
        }

        /**
         * Serializes the result of the method for the reply.
         *
         * @param returnedValue The result of the method
         * @param replyProps    The properties of the reply
         * @param state         The message, as the method is bound to it
         * @return The body of the reply
         */
        private byte[] serialize(Object returnedValue, MutableBasicProperties replyProps, RabbitConsumerState state) {
            Argument<?> replyType = resultType != null ? resultType : Argument.of(returnedValue.getClass());
            RabbitMessageSerDes serDes = serDesRegistry
                    .findSerdes(replyType)
                    .map(RabbitMessageSerDes.class::cast)
                    .orElseThrow(() -> new RabbitListenerException(String.format(
                            "Could not find a serializer for the body argument of type [%s]",
                            returnedValue.getClass().getName()), bean, state));

            return serDes.serialize(returnedValue, replyProps);
        }
    }

    /**
     * Creates the consumer of a queue with the given index.
     */
    @FunctionalInterface
    private interface ConsumerFactory {
        /**
         * @param idx The index of the consumer
         * @return The consumer
         * @throws IOException if the consumer cannot subscribe to the queue
         */
        RecoverableConsumerWrapper create(int idx) throws IOException;
    }

    /**
     * This wrapper around a {@link com.rabbitmq.client.DefaultConsumer} allows to handle the different signals from
     * the underlying channel and to react accordingly.
     * <p>
     * If the consumer is canceled due to an external event (like an unavailable queue) we will try to recover from it.
     * Exceptions that are caused by the consumer itself will not trigger the recovery process. In such a case the
     * consumer will no longer receive any messages.
     *
     * @see com.rabbitmq.client.Consumer#handleShutdownSignal(String, ShutdownSignalException)
     * @see com.rabbitmq.client.Consumer#handleCancel(String)
     */
    private class RecoverableConsumerWrapper {
        final String consumerTag;
        private final @Nullable ExecutorService executorService;
        private final Executor completionExecutor;
        private final String queue;
        private final boolean exclusive;
        private final Map<String, Object> arguments;
        private final ChannelPool channelPool;
        private final Integer prefetch;
        private final DeliverCallback deliverCallback;
        /**
         * The messages that wait for an asynchronous listener, which the consumers of this wrapper share: one that replaces
         * another doesn't have the listener called while it handles a message of the other.
         */
        private final @Nullable WaitingMessages asyncMessages;
        private final AtomicInteger handlingDeliveryCount = new AtomicInteger();
        private final CompletableFuture<Void> drained = new CompletableFuture<>();
        private final boolean autoAcknowledgment;
        private com.rabbitmq.client.DefaultConsumer consumer;
        private volatile boolean canceled = false;

        /**
         * Create the consumer and register ({@code Channel.basicConsume}) it with a dedicated channel from the
         * provided pool.
         *
         * @throws IOException in case no channel is available or the registration of the consumer fails
         */
        RecoverableConsumerWrapper(String queue, String consumerTag, @Nullable ExecutorService executorService, Executor completionExecutor,
                                   boolean exclusive, Map<String, Object> arguments, ChannelPool channelPool,
                                   Integer prefetch, DeliverCallback deliverCallback, boolean autoAcknowledgment)
                throws IOException {
            this.queue = queue;
            this.consumerTag = consumerTag;
            this.executorService = executorService;
            this.completionExecutor = completionExecutor;
            this.exclusive = exclusive;
            this.arguments = arguments;
            this.channelPool = channelPool;
            this.prefetch = prefetch;
            this.deliverCallback = deliverCallback;
            this.asyncMessages = deliverCallback.isAsync() ? new WaitingMessages() : null;
            this.autoAcknowledgment = autoAcknowledgment;

            Channel channel = null;
            try {
                channel = channelPool.getChannel();
                consumer = createConsumer(channel);
            } catch (IOException e) {
                if (channel != null) {
                    channelPool.returnChannel(channel);
                }
                throw e;
            }
        }

        /**
         * Cancel the consumer subscription without waiting for in-flight deliveries. The channel is kept.
         * {@link #drained} completes once no delivery is being handled any more.
         */
        void stopConsuming() {
            synchronized (this) {
                if (!canceled) {
                    canceled = true;
                    if (consumer != null) {
                        try {
                            consumer.getChannel().basicCancel(consumerTag);
                        } catch (IOException | AlreadyClosedException e) {
                            // ignore
                        }
                    }
                }
            }
            completeIfDrained();
        }

        private void deliveryHandled() {
            handlingDeliveryCount.decrementAndGet();
            completeIfDrained();
        }

        private void completeIfDrained() {
            if (canceled && handlingDeliveryCount.get() == 0) {
                drained.complete(null);
            }
        }

        /**
         * Cancel the consumer, wait for in-flight deliveries and return the associated channel to the pool.
         */
        public synchronized void cancel() {
            stopConsuming();
            // without one, as the broker cancelled it or its channel failed, its messages can still be handled
            com.rabbitmq.client.DefaultConsumer canceledConsumer = consumer;
            try {
                while (handlingDeliveryCount.get() > 0) {
                    this.wait(500);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                consumers.remove(this);
                if (canceledConsumer != null && release(canceledConsumer)) {
                    channelPool.returnChannel(canceledConsumer.getChannel());
                }
            }
        }

        /**
         * Whoever lets go of a consumer returns its channel. The broker may cancel it while {@link #cancel()} waits.
         *
         * @param released The consumer
         * @return Whether it was the consumer of this wrapper until now
         */
        private synchronized boolean release(com.rabbitmq.client.DefaultConsumer released) {
            if (consumer != released) {
                return false;
            }
            consumer = null;
            return true;
        }

        private void performConsumerRecovery() {
            com.rabbitmq.client.DefaultConsumer recoveredConsumer = null;
            int recoveryAttempts = 0;
            while (recoveredConsumer == null) {
                Channel channel = null;
                try {
                    synchronized (this) {
                        if (canceled) {
                            return;
                        }
                        LOG.debug("consumer [{}] recovery attempt: {}", consumerTag, recoveryAttempts + 1);
                        channel = channelPool.getChannelWithRecoveringDelay(recoveryAttempts++);
                        recoveredConsumer = createConsumer(channel);
                        consumer = recoveredConsumer;
                    }
                } catch (IOException e) {
                    if (channel != null) {
                        channelPool.returnChannel(channel);
                    }
                    LOG.warn("Recovery attempt {} for consumer [{}] failed, will retry.",
                            recoveryAttempts, consumerTag, e);
                } catch (InterruptedException e) {
                    LOG.warn("The consumer [{}] recovery was interrupted. The consumer will not recover.",
                            consumerTag, e);
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            LOG.info("consumer [{}] recovered", consumerTag);
        }

        private com.rabbitmq.client.DefaultConsumer createConsumer(Channel channel) throws IOException {
            setChannelPrefetch(prefetch, channel);

            com.rabbitmq.client.DefaultConsumer consumer = new com.rabbitmq.client.DefaultConsumer(channel) {

                /** The messages delivered while an asynchronous listener handles one. It also guards the fields below. */
                private final WaitingMessages waiting = asyncMessages != null ? asyncMessages : new WaitingMessages();
                /** The messages that need the channel, to be acknowledged or replied to. */
                private int outstanding;
                /** Several messages can be replied to at once if the listener has an executor. */
                private final Lock publishing = new ReentrantLock();
                private boolean returnChannel;
                private int shutdowns;

                /**
                 * The consumer was irregular terminated. This may be caused by a deleted or temporary unavailable
                 * queue.
                 * <p>
                 * This kind of infrastructure failure may happen due to RabbitMQ cluster node restarts or other
                 * external actions. The client application will most likely be unable to restore the infrastructure,
                 * but it should return to normal operation as soon as the external infrastructure problem is solved.
                 * e.g. the RabbitMQ node restart is complete and the queue is available again.
                 */
                @Override
                public void handleCancel(String consumerTag) throws IOException {
                    boolean released = release(this);
                    if (released) {
                        returnChannelWhenHandled();
                    }

                    if (channelPool.isTopologyRecoveryEnabled() && getChannel() instanceof RecoverableChannel) {
                        LOG.warn("The consumer [{}] subscription was canceled, a recovery will be tried.",
                                consumerTag);
                        // it retries until the queue is available, and the messages being handled may need this thread
                        Thread.startVirtualThread(RecoverableConsumerWrapper.this::performConsumerRecovery);
                    } else {
                        LOG.warn("The RabbitMQ consumer [{}] was canceled. Recovery is not enabled. It will no longer receive messages",
                                consumerTag);
                        // without a wait for the messages being handled, which may need this thread
                        stopConsuming();
                        if (released) {
                            drained.thenRun(() -> consumers.remove(RecoverableConsumerWrapper.this));
                        }
                    }
                }

                /**
                 * A shutdown signal from the channel or the underlying connection does not always imply that the
                 * consumer is no longer usable. If the automatic topology recovery is active and the shutdown
                 * was not initiated by the application it will be recovered by the RabbitMQ client.
                 * <p>
                 * If the topology recovery is enabled we will also try to recover the consumer if (only) its channel
                 * fails. These events are not handled by the RabbitMQ client itself as they are most likely application
                 * specific. Also some edge cases like a delivery acknowledgement timeout may cause a channel shutdown.
                 * The registered exception handler of the consumer may handle these cases and it is possible to
                 * resume message handling by re-registering the consumer on a new channel.
                 */
                @Override
                public void handleShutdownSignal(String consumerTag, ShutdownSignalException sig) {
                    // the broker delivers again what is not acknowledged, and the client can open this channel again
                    int dropped = 0;
                    synchronized (waiting) {
                        shutdowns++;
                        if (!autoAcknowledgment) {
                            // not kept until the listener is done, as each time the broker delivers them again adds as many
                            int waited = waiting.messages.size();
                            waiting.messages.removeIf(message -> message.consumer() == this);
                            dropped = waited - waiting.messages.size();
                        }
                    }
                    for (int i = 0; i < dropped; i++) {
                        handled();
                    }
                    if (getChannel() instanceof RecoverableChannel && sig.isHardError()) {
                        // The RabbitMQ client automatic recovery is only triggered by connection errors.
                        // The consumer will be recovered by the client, so no additional handling here.
                        LOG.info("The underlying connection was terminated. Automatic recovery attempt is underway for consumer [{}]",
                                consumerTag);
                    } else if (channelPool.isTopologyRecoveryEnabled() && getChannel() instanceof RecoverableChannel) {
                        LOG.info("The channel of this consumer was terminated. Automatic recovery attempt is underway for consumer [{}]",
                                consumerTag, sig);
                        if (release(this)) {
                            channelPool.returnChannel(getChannel());
                        }
                        // it retries until the queue is available, and the messages being handled may need this thread
                        Thread.startVirtualThread(RecoverableConsumerWrapper.this::performConsumerRecovery);
                    } else {
                        LOG.error("The channel was closed. Recovery is not enabled. The consumer [{}] will no longer receive messages",
                                consumerTag, sig);
                        // without a wait for the messages being handled, which may need this thread
                        stopConsuming();
                        if (release(this)) {
                            drained.thenRun(() -> consumers.remove(RecoverableConsumerWrapper.this));
                            returnChannelWhenHandled();
                        }
                    }
                }

                @Override
                public void handleDelivery(String consumerTag, Envelope envelope, AMQP.BasicProperties properties, byte[] body)
                        throws IOException {
                    // If the broker forces the channel to close, the client may already have prefetched messages in
                    // memory and will call handleDelivery for these messages, even if they are re-queued by the broker.
                    // The client will be unable to acknowledge these messages. So it is safe to silently discard
                    // them, without bothering the callback handler.
                    // In addition, consuming of queued messages is stopped when the consumer is canceled.
                    // Count first, so a delivery that passes the check is always awaited by a concurrent shutdown.
                    handlingDeliveryCount.incrementAndGet();
                    if (canceled || !getChannel().isOpen()) {
                        deliveryHandled();
                        return;
                    }
                    Delivery delivery = new Delivery(envelope, properties, body);
                    int deliveredAfter;
                    synchronized (waiting) {
                        outstanding++;
                        deliveredAfter = shutdowns;
                        if (executorService == null) {
                            if (waiting.handling) {
                                // with the consumer canceled meanwhile, it is as one that is delivered then
                                waiting.messages.add(new WaitingMessage(this, () -> handle(delivery, deliveredAfter, canceled, this::handleNext)));
                                return;
                            }
                            waiting.handling = true;
                        }
                    }
                    if (executorService != null) {
                        try {
                            executorService.submit(() -> handle(delivery, deliveredAfter, false, () -> { }));
                        } catch (RejectedExecutionException e) {
                            // nothing handles the message, which the client is told and closes the channel for
                            handled();
                            throw e;
                        }
                    } else {
                        handle(delivery, deliveredAfter, false, this::handleNext);
                    }
                }

                /**
                 * Handles the next message that waits for an asynchronous listener to be done with the one before. Each
                 * is handled in a task of its own, so that other consumers get their turn.
                 */
                private void handleNext() {
                    Runnable next;
                    synchronized (waiting) {
                        WaitingMessage message = waiting.messages.poll();
                        if (message == null) {
                            waiting.handling = false;
                            return;
                        }
                        next = message.handle();
                    }
                    try {
                        completionExecutor.execute(next);
                    } catch (RejectedExecutionException e) {
                        // the application stops, and waits for the messages that are being handled
                        Thread.startVirtualThread(next);
                    }
                }

                /**
                 * Handles a message, without a thread that waits if the listener is asynchronous: the listener may itself
                 * wait for a message, such as a reply, that needs a thread of the consumers.
                 *
                 * @param delivery       The message
                 * @param deliveredAfter The number of shutdowns of the channel before the message was delivered
                 * @param discard        Whether the message is to be left to another consumer
                 * @param after          What to do once the message is handled
                 */
                private void handle(Delivery delivery, int deliveredAfter, boolean discard, Runnable after) {
                    CompletableFuture<Settlement> settlement = null;
                    try {
                        // the broker does not deliver again what it acknowledged as it delivered it
                        boolean deliveredAgain = !autoAcknowledgment && (!getChannel().isOpen() || shutdowns() != deliveredAfter);
                        if (discard && !autoAcknowledgment && !deliveredAgain) {
                            requeue(delivery);
                        } else if (!deliveredAgain) {
                            settlement = deliverCallback.handle(getChannel(), publishing, delivery);
                        }
                    } finally {
                        if (settlement == null) {
                            handled();
                            after.run();
                        }
                    }
                    if (settlement != null) {
                        // not on a thread of the consumers: the application may have few, and a listener may hold them
                        settlement.thenAccept(message -> Thread.startVirtualThread(() -> {
                            try {
                                // the channel can be closed already where its consumer is yet to be told
                                message.settle(!getChannel().isOpen() || shutdowns() != deliveredAfter);
                            } finally {
                                handled();
                                after.run();
                            }
                        }));
                    }
                }

                private void requeue(Delivery delivery) {
                    try {
                        getChannel().basicNack(delivery.getEnvelope().getDeliveryTag(), false, true);
                    } catch (IOException | AlreadyClosedException e) {
                        LOG.debug("The consumer [{}] is canceled, and a message could not be requeued. The broker does so as the channel is closed.", consumerTag, e);
                    }
                }

                private int shutdowns() {
                    synchronized (waiting) {
                        return shutdowns;
                    }
                }

                private void handled() {
                    boolean last;
                    synchronized (waiting) {
                        outstanding--;
                        last = returnChannel && outstanding == 0;
                    }
                    if (last) {
                        channelPool.returnChannel(getChannel());
                    }
                    deliveryHandled();
                }

                /**
                 * Returns the channel once no message needs it any more, as others can use it from then on.
                 */
                private void returnChannelWhenHandled() {
                    synchronized (waiting) {
                        returnChannel = true;
                        if (outstanding > 0) {
                            return;
                        }
                    }
                    channelPool.returnChannel(getChannel());
                }
            };

            channel.basicConsume(queue, autoAcknowledgment, consumerTag, false, exclusive, arguments, consumer);
            return consumer;
        }
    }
}
