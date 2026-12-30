import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { Queue, RabbitListener, RabbitProperty } from "java:io.micronaut.rabbitmq.annotation";
import { Integer } from "java:java.lang";
import type { bytes } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "PropertiesSpec" })
// tag::clazz[]
@OneObject
@RabbitListener
export class ProductListener {
    readonly messageProperties: string[] = [];

    @Queue("product")
    @RabbitProperty({ name: "x-priority", value: "10", type: Integer }) // <1>
    receive(data: bytes,
            @RabbitProperty("userId") user: string, // <2>
            @RabbitProperty contentType: string | null, // <3>
            appId: string): void { // <4>
        this.messageProperties.push(`${user}|${contentType}|${appId}`);
    }
}
// end::clazz[]
