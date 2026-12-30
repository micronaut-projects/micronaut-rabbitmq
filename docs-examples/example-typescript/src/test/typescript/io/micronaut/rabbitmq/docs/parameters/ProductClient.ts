import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { Binding, RabbitClient } from "java:io.micronaut.rabbitmq.annotation";
import { provided, type bytes } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "BindingSpec" })
// tag::clazz[]
@RabbitClient
export abstract class ProductClient {

    @Binding("product") // <1>
    send(data: bytes): Promise<void> { return provided(); }

    sendTo(@Binding binding: string, data: bytes): Promise<void> { return provided(); } // <2>
}
// end::clazz[]
