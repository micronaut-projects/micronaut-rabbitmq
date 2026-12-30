import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import type { bytes } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "CustomExecutorSpec" })
// tag::clazz[]
@OneObject
@RabbitListener
export class ProductListener {
    readonly messageLengths: string[] = [];

    @Queue({ value: "product", executor: "product-listener" }) // <1>
    receive(data: bytes): void {
        this.messageLengths.push(new TextDecoder().decode(new Uint8Array(data)));
        console.log(`TypeScript received ${data.length} bytes from RabbitMQ`);
    }
}
// end::clazz[]
