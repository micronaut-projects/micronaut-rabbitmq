import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { ApplicationEventListener } from "java:io.micronaut.context.event";
import { RabbitConsumerStarting } from "java:io.micronaut.rabbitmq.event";
import { Singleton } from "java:jakarta.inject";
// end::imports[]

@Requires({ property: "spec.name", value: "RabbitListenerEventsSpec" })
// tag::clazz[]
@Singleton
export class MyStartingEventListener implements ApplicationEventListener.Required<RabbitConsumerStarting> {

    onApplicationEvent(event: RabbitConsumerStarting): void {
        console.info(`RabbitMQ consumer: ${event.getSource()} (method: ${event.getMethod()}) is subscribing to: ${event.getQueue()}`);
    }
}
// end::clazz[]
