import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { Binding, RabbitClient, RabbitProperty } from "java:io.micronaut.rabbitmq.annotation";
import { provided, type bytes } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "PropertiesSpec" })
// tag::clazz[]
@RabbitClient
@RabbitProperty({ name: "appId", value: "myApp" }) // <1>
@RabbitProperty({ name: "userId", value: "admin" })
export abstract class ProductClient {

    @Binding("product")
    @RabbitProperty({ name: "contentType", value: "application/json" }) // <2>
    @RabbitProperty({ name: "userId", value: "guest" })
    send(data: bytes): Promise<void> { return provided(); }

    @Binding("product")
    sendAs(@RabbitProperty("userId") user: string,
           @RabbitProperty contentType: string | null,
           data: bytes): Promise<void> { return provided(); } // <3>
}
// end::clazz[]
