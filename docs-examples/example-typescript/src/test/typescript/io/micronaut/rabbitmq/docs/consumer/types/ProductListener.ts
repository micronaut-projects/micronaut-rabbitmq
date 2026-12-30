import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { BasicProperties, Channel, Envelope } from "java:com.rabbitmq.client";
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import type { bytes } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "TypeBindingSpec" })
// tag::clazz[]
@OneObject
@RabbitListener
export class ProductListener {
    readonly messages: string[] = [];

    @Queue("product")
    receive(data: bytes,
            envelope: Envelope, // <1>
            basicProperties: BasicProperties, // <2>
            channel: Channel): void { // <3>
        this.messages.push(
            `exchange: [${envelope.getExchange()}], routingKey: [${envelope.getRoutingKey()}], ` +
            `contentType: [${basicProperties.getContentType()}]`
        );
    }
}
// end::clazz[]
