import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import type { bytes, int } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "PublisherAcknowledgeSpec" })
// tag::clazz[]
@OneObject
@RabbitListener // <1>
export class ProductListener {
    readonly messageLengths: int[] = [];

    @Queue("product") // <2>
    receive(data: bytes): void { // <3>
        this.messageLengths.push(data.length);
        console.log(`TypeScript received ${data.length} bytes from RabbitMQ`);
    }
}
// end::clazz[]
