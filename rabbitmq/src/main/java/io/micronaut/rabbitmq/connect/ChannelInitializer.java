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
package io.micronaut.rabbitmq.connect;

import com.rabbitmq.client.Channel;
import io.micronaut.context.event.BeanCreatedEvent;
import io.micronaut.context.event.BeanCreatedEventListener;
import io.micronaut.context.exceptions.BeanInstantiationException;
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownConnection;
import io.micronaut.rabbitmq.connect.recovery.TemporarilyDownException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Optional;

/**
 * A base class to extend from to do initialization work with
 * a channel before any consumers or producers are created.
 *
 * @author James Kleeh
 * @since 1.1.0
 */
public abstract class ChannelInitializer implements BeanCreatedEventListener<ChannelPool>, ChannelPoolInitializer {
    private static final Logger LOG = LoggerFactory.getLogger(ChannelInitializer.class);

    /**
     * Do any work with a channel.
     *
     * @param channel The channel to use
     * @param name The name of the channel pool, like configured under `rabbitmq.servers`
     * @throws IOException If any error occurs
     */
    @Override
    public void initialize(Channel channel, String name) throws IOException {
        //no-op
    }

    @Override
    public ChannelPool onCreated(BeanCreatedEvent<ChannelPool> event) {
        return initialize(event, this);
    }

    static ChannelPool initialize(BeanCreatedEvent<ChannelPool> event, ChannelPoolInitializer initializer) {
        ChannelPool pool = event.getBean();
        Channel channel = null;
        try {
            channel = pool.getChannel();
            initializer.initialize(channel, pool.getName());
        } catch (Throwable e) {
            if (LOG.isErrorEnabled()) {
                LOG.error("Initialization of the channel has failed due to error", e);
            }
            // Check if the connection is just temporarily down
            if (e instanceof TemporarilyDownException temp) {
                // We will try to initialize the channel again when it's eventually up
                initializeWhenUp(event, temp.getConnection(), c -> {
                    Channel ch = pool.getChannel();
                    try {
                        initializer.initialize(ch, pool.getName());
                    } finally {
                        pool.returnChannel(ch);
                    }
                });
                return pool;
            }
            if (e instanceof Error error) {
                throw error;
            }
            throw new BeanInstantiationException("Initialization of the channel has failed", e);
        } finally {
            if (channel != null) {
                pool.returnChannel(channel);
            }
        }
        return pool;
    }

    /**
     * Initializes the pool once its connection is eventually up. The listener is kept by the context's
     * {@link ChannelPoolInitializers}, which removes it as the context closes, so that a connection that outlives the
     * context does not run the initializer of a closed one.
     *
     * @param event      The creation of the pool
     * @param connection The connection that is still down
     * @param listener   Initializes the pool
     */
    private static void initializeWhenUp(BeanCreatedEvent<ChannelPool> event, TemporarilyDownConnection connection,
                                         TemporarilyDownConnection.EventuallyUpListener listener) {
        Optional<ChannelPoolInitializers> initializers = event.getSource().findBean(ChannelPoolInitializers.class);
        if (initializers.isPresent()) {
            initializers.get().initializeWhenUp(connection, listener);
        } else {
            connection.addEventuallyUpListener(listener);
        }
    }
}
