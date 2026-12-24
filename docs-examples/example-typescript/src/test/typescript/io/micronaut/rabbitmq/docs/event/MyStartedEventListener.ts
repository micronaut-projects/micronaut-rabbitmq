import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { ApplicationEventListener } from "java:io.micronaut.context.event";
import { RabbitConsumerStarted } from "java:io.micronaut.rabbitmq.event";
import { Singleton } from "java:jakarta.inject";
// end::imports[]

@Requires({ property: "spec.name", value: "RabbitListenerEventsSpec" })
// tag::clazz[]
@Singleton
export class MyStartedEventListener implements ApplicationEventListener.Required<RabbitConsumerStarted> {

    onApplicationEvent(event: RabbitConsumerStarted): void {
        console.info(`RabbitMQ consumer: ${event.getSource()} (method: ${event.getMethod()}) just subscribed to: ${event.getQueue()}`);
    }
}
// end::clazz[]
