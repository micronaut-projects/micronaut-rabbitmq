import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import { ProductInfo } from "./ProductInfo";
// end::imports[]

@Requires({ property: "spec.name", value: "ProductInfoSerDesSpec" })
// tag::clazz[]
@OneObject
@RabbitListener
export class ProductListener {
    readonly messages: ProductInfo[] = [];

    @Queue("product")
    receive(productInfo: ProductInfo): void { // <1>
        this.messages.push(productInfo);
    }
}
// end::clazz[]
