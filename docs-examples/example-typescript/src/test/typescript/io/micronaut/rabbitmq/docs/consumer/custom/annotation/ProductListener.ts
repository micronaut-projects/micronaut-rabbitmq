import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import type { bytes, long } from "micronaut";
import { DeliveryTag } from "./DeliveryTag";
// end::imports[]

@Requires({ property: "spec.name", value: "DeliveryTagSpec" })
// tag::clazz[]
@OneObject
@RabbitListener
export class ProductListener {
    readonly messages: long[] = [];

    @Queue("product")
    receive(data: bytes, @DeliveryTag tag: long): void { // <1>
        this.messages.push(tag);
    }
}
// end::clazz[]
