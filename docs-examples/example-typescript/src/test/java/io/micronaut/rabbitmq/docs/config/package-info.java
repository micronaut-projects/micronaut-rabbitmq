/**
 * The example in this package replaces the credentials of every connection factory, so only its own test loads it.
 * The condition is here because the guide shows the whole file of the example.
 */
@Configuration
@Requires(property = "spec.name", value = "ConnectionFactoryInterceptorSpec")
package io.micronaut.rabbitmq.docs.config;

import io.micronaut.context.annotation.Configuration;
import io.micronaut.context.annotation.Requires;
