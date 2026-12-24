import { Connection, ConnectionFactory } from "java:com.rabbitmq.client";
import { DefaultCredentialsProvider } from "java:com.rabbitmq.client.impl";
import { Property, Requires } from "java:io.micronaut.context.annotation";
import { BeanCreatedEvent, BeanCreatedEventListener } from "java:io.micronaut.context.event";
import { Order } from "java:io.micronaut.core.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject, Singleton } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";

/**
 * Tests config/ConnectionFactoryInterceptor. It is not in that package, whose condition would switch off the test and
 * the wrong credentials together with the interceptor.
 */
@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "ConnectionFactoryInterceptorSpec" })
export class ConnectionFactoryInterceptorSpec {
    @Inject private readonly connection!: Connection;

    @Test
    testTheCredentialsOfTheInterceptorAreUsed(): void {
        Assertions.assertTrue(this.connection.isOpen());
    }
}

/** Runs before the interceptor: without the interceptor RabbitMQ refuses the connection. */
@Requires({ property: "spec.name", value: "ConnectionFactoryInterceptorSpec" })
@Singleton
@Order(-100)
export class WrongCredentials implements BeanCreatedEventListener<ConnectionFactory> {
    onCreated(event: BeanCreatedEvent<ConnectionFactory>): ConnectionFactory {
        const connectionFactory = event.getBean();
        connectionFactory.setCredentialsProvider(new DefaultCredentialsProvider("wrong", "wrong"));
        return connectionFactory;
    }
}
