import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import type { bytes } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "QuickstartSpec" })
// tag::clazz[]
@OneObject
@RabbitListener // <1>
export class ProductListener {
    readonly messageLengths: string[] = [];

    @Queue("product") // <2>
    receive(data: bytes): void { // <3>
        this.messageLengths.push(new TextDecoder().decode(new Uint8Array(data)));
        console.log(`TypeScript received ${data.length} bytes from RabbitMQ`);
    }
}
// end::clazz[]
