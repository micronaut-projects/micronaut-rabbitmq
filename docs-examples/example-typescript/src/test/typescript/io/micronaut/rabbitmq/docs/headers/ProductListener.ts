import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { MessageHeader } from "java:io.micronaut.messaging.annotation";
import { Queue, RabbitHeaders, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import type { bytes, long } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "HeadersSpec" })
// tag::clazz[]
@OneObject
@RabbitListener
export class ProductListener {
    readonly messageProperties: string[] = [];

    @Queue("product")
    receive(data: bytes,
            @MessageHeader("x-product-sealed") sealed: boolean, // <1>
            @MessageHeader("x-product-count") count: long, // <2>
            @MessageHeader productSize: string | null): void { // <3>
        this.messageProperties.push(`${sealed}|${count}|${productSize}`);
    }

    @Queue("product")
    receiveHeaders(data: bytes,
                   @RabbitHeaders headers: Map<string, any>): void { // <4>
        const productSize = headers.get("productSize") ?? null;
        this.messageProperties.push(
            `${headers.get("x-product-sealed")}|${headers.get("x-product-count")}|${productSize}`
        );
    }
}
// end::clazz[]
