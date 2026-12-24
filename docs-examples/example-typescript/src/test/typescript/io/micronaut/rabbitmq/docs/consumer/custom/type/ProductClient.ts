import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { MessageHeader } from "java:io.micronaut.messaging.annotation";
import { Binding, RabbitClient } from "java:io.micronaut.rabbitmq.annotation";
import { provided, type bytes, type long } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "ProductInfoSpec" })
// tag::clazz[]
@RabbitClient
@MessageHeader({ name: "x-product-sealed", value: "true" }) // <1>
@MessageHeader({ name: "productSize", value: "large" })
export abstract class ProductClient {

    @Binding("product")
    @MessageHeader({ name: "x-product-count", value: "10" }) // <2>
    @MessageHeader({ name: "productSize", value: "small" })
    send(data: bytes): Promise<void> { return provided(); }

    @Binding("product")
    sendWithSize(@MessageHeader productSize: string | null, // <3>
                 @MessageHeader("x-product-count") count: long,
                 data: bytes): Promise<void> { return provided(); }
}
// end::clazz[]
