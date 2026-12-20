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
package io.micronaut.rabbitmq.metrics;

import com.rabbitmq.client.Connection;
import io.micronaut.configuration.metrics.annotation.RequiresMetrics;
import io.micronaut.context.BeanRegistration;
import io.micronaut.context.annotation.Requires;
import io.micronaut.context.env.DevelopmentActive;
import io.micronaut.context.reload.BeanRetentionPolicy;
import io.micronaut.core.annotation.Internal;
import io.micronaut.core.util.StringUtils;
import jakarta.inject.Singleton;

import static io.micronaut.configuration.metrics.micrometer.MeterRegistryFactory.MICRONAUT_METRICS_BINDERS;

/**
 * Keeps development mode from retaining a RabbitMQ connection across a restart while the RabbitMQ metrics are
 * collected. A connection records its metrics through the collector {@link RabbitMetricsInterceptor} gave it when it
 * was created, which is bound to the meter registry of that context: retained, it would keep recording into the
 * registry of a stopped context. Refused, the connection is closed with the context, and so is the channel pool that
 * holds it, and the next context opens one that records into its own registry.
 *
 * <p>The policies are those of the context that stops, so this one does not see the metrics being enabled by the
 * restart itself: the connection and its channel pool are released then by the change under
 * {@code micronaut.metrics} their {@link io.micronaut.context.annotation.Retain} declares.</p>
 *
 * <p>It exists only in development mode, where a launcher consults it as it restarts the application, and only when
 * {@link RabbitMetricsInterceptor} does, so nothing of it is on the path of a message.</p>
 *
 * @author graemerocher
 * @since 5.2.0
 */
@Internal
@Singleton
@DevelopmentActive
@RequiresMetrics
@Requires(property = MICRONAUT_METRICS_BINDERS + ".rabbitmq.enabled", notEquals = StringUtils.FALSE)
final class RabbitMetricsRetentionPolicy implements BeanRetentionPolicy {

    @Override
    public Decision decide(BeanRegistration<?> registration) {
        return Connection.class.isAssignableFrom(registration.getBeanDefinition().getBeanType())
                ? Decision.REFUSE : Decision.ABSTAIN;
    }
}
