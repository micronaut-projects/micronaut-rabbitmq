import { ConnectionFactory } from "java:com.rabbitmq.client";
import { DefaultCredentialsProvider } from "java:com.rabbitmq.client.impl";
import { BeanCreatedEvent, BeanCreatedEventListener } from "java:io.micronaut.context.event";
import { Singleton } from "java:jakarta.inject";

@Singleton
export class ConnectionFactoryInterceptor implements BeanCreatedEventListener<ConnectionFactory> {

    onCreated(event: BeanCreatedEvent<ConnectionFactory>): ConnectionFactory {
        const connectionFactory = event.getBean();
        connectionFactory.setCredentialsProvider(new DefaultCredentialsProvider("guest", "guest"));
        return connectionFactory;
    }
}
