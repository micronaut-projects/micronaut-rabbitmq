import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { MessageBody } from "java:io.micronaut.messaging.annotation";
import { Binding, RabbitClient } from "java:io.micronaut.rabbitmq.annotation";
import { provided } from "micronaut";
import { ProductInfo } from "./ProductInfo";
// end::imports[]

@Requires({ property: "spec.name", value: "ProductInfoSerDesSpec" })
// tag::clazz[]
@RabbitClient
export abstract class ProductClient {

    @Binding("product")
    send(@MessageBody data: ProductInfo): Promise<void> { return provided(); }
}
// end::clazz[]
