import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { Binding, RabbitClient, RabbitProperty } from "java:io.micronaut.rabbitmq.annotation";
import { provided } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "RpcUppercaseSpec" })
// tag::clazz[]
@RabbitClient
@RabbitProperty({ name: "replyTo", value: "amq.rabbitmq.reply-to" }) // <1>
export abstract class ProductClient {

    @Binding("product")
    send(data: string): Promise<string> { return provided(); } // <2>

    @Binding("product")
    sendReactive(data: string): AsyncIterable<string> { return provided(); } // <3>
}
// end::clazz[]
