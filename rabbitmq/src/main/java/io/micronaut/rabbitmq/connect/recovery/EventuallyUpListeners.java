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
package io.micronaut.rabbitmq.connect.recovery;

import io.micronaut.core.annotation.Internal;
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection.EventuallyUpListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The listeners of a {@link TemporarilyDownConnection} that are notified once it is up, in the order they were added.
 *
 * <p>The connection is initialized once, so the listeners are notified once, and released as they are. They run one
 * after another, so that a listener that subscribes a consumer runs after the channel initializer added before it has
 * declared the queue: one added while they are notified is notified after them, by the same thread, and one added once
 * they all were is notified at once, as nothing added before it is still running.</p>
 *
 * @author graemerocher
 * @since 5.2.0
 */
@Internal
final class EventuallyUpListeners {

    private static final Logger LOG = LoggerFactory.getLogger(EventuallyUpListeners.class);

    private final Deque<EventuallyUpListener> pending = new ArrayDeque<>();
    /**
     * Whether every listener was notified, guarded by {@link #pending}.
     */
    private boolean notified;

    /**
     * Adds a listener notified once the connection is up, or notifies it at once if every listener was notified
     * already: a listener added as the connection comes up, after the attempt that found it down, is not missed.
     *
     * @param connection The connection
     * @param listener   The listener
     */
    void add(TemporarilyDownConnection connection, EventuallyUpListener listener) {
        synchronized (pending) {
            if (!notified) {
                pending.addLast(listener);
                return;
            }
        }
        notify(connection, listener);
    }

    /**
     * Removes a listener that was not notified yet.
     *
     * @param listener The listener
     */
    void remove(EventuallyUpListener listener) {
        synchronized (pending) {
            pending.remove(listener);
        }
    }

    /**
     * Notifies the listeners that the connection is up, one after another in the order they were added, including
     * those added meanwhile.
     *
     * @param connection The connection
     */
    void connectionInitialized(TemporarilyDownConnection connection) {
        while (true) {
            EventuallyUpListener next;
            synchronized (pending) {
                next = pending.pollFirst();
                if (next == null) {
                    notified = true;
                    return;
                }
            }
            notify(connection, next);
        }
    }

    private static void notify(TemporarilyDownConnection connection, EventuallyUpListener listener) {
        try {
            listener.onConnectionInitialized(connection);
        } catch (Exception e) {
            LOG.error("Callback threw an exception", e);
        }
    }
}
