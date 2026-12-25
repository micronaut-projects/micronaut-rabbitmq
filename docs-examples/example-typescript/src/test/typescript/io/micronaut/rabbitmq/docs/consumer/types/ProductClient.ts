import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { Binding, RabbitClient } from "java:io.micronaut.rabbitmq.annotation";
import { provided, type bytes } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "TypeBindingSpec" })
// tag::clazz[]
@RabbitClient // <1>
export abstract class ProductClient {

    @Binding("product") // <2>
    send(data: bytes, contentType: string): Promise<void> { return provided(); } // <3>
}
// end::clazz[]
