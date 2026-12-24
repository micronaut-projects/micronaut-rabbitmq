import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import type { bytes, int } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "BindingSpec" })
// tag::clazz[]
@OneObject
@RabbitListener
export class ProductListener {
    readonly messageLengths: int[] = [];

    @Queue("product") // <1>
    receive(data: bytes): void {
        this.messageLengths.push(data.length);
    }
}
// end::clazz[]
