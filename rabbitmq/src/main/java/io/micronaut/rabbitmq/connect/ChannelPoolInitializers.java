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

import io.micronaut.context.event.BeanCreatedEvent;
import io.micronaut.context.event.BeanCreatedEventListener;
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection;
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection.EventuallyUpListener;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Singleton;

import java.util.ArrayList;
import java.util.List;

/**
 * Applies {@link ChannelPoolInitializer} beans that do not use the legacy
 * {@link ChannelInitializer} base class.
 *
 * <p>It also keeps the listeners that initialize a pool once its connection is eventually up, whatever the kind of
 * initializer, and removes them as the context closes: a connection that outlives the context, such as one development
 * mode retains across a restart while the broker is down, then runs only the initializers of the context that adopts
 * it when the broker is up.</p>
 *
 * @author James Kleeh
 * @since 5.10.0
 */
@Singleton
final class ChannelPoolInitializers implements BeanCreatedEventListener<ChannelPool> {

    private final List<ChannelPoolInitializer> initializers;
    private final List<Runnable> pendingInitializations = new ArrayList<>();
    private boolean closed;

    ChannelPoolInitializers(List<ChannelPoolInitializer> initializers) {
        this.initializers = initializers;
    }

    @Override
    public ChannelPool onCreated(BeanCreatedEvent<ChannelPool> event) {
        for (ChannelPoolInitializer initializer : initializers) {
            if (!(initializer instanceof ChannelInitializer)) {
                ChannelInitializer.initialize(event, initializer);
            }
        }
        return event.getBean();
    }

    /**
     * Initializes a pool once its connection is eventually up, unless the context closed in the meantime. The
     * initialization runs under the lock {@link #close()} takes and is skipped once the context is closed: a connection
     * that comes up as the context closes, and notifies a listener {@link #close()} could not remove any more, either
     * runs it before the close completes or not at all.
     *
     * @param connection The connection that is still down
     * @param listener   Initializes the pool, once it is up
     */
    void initializeWhenUp(TemporarilyDownConnection connection, EventuallyUpListener listener) {
        EventuallyUpListener unlessClosed = c -> {
            synchronized (pendingInitializations) {
                if (!closed) {
                    listener.onConnectionInitialized(c);
                }
            }
        };
        synchronized (pendingInitializations) {
            if (closed) {
                return;
            }
            connection.addEventuallyUpListener(unlessClosed);
            pendingInitializations.add(() -> connection.removeEventuallyUpListener(unlessClosed));
        }
    }

    /**
     * Removes the listeners of the pools whose connection is still down.
     */
    @PreDestroy
    void close() {
        List<Runnable> pending;
        synchronized (pendingInitializations) {
            closed = true;
            pending = List.copyOf(pendingInitializations);
            pendingInitializations.clear();
        }
        pending.forEach(Runnable::run);
    }
}
