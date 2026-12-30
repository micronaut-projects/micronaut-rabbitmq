import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
// end::imports[]

@Requires({ property: "spec.name", value: "RpcUppercaseSpec" })
// tag::clazz[]
@RabbitListener
export class ProductListener {

    @Queue("product")
    toUpperCase(data: string): string { // <1>
        return data.toUpperCase(); // <2>
    }
}
// end::clazz[]
