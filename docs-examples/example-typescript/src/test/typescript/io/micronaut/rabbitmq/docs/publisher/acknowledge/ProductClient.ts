import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { Binding, RabbitClient } from "java:io.micronaut.rabbitmq.annotation";
import { provided, type bytes } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "PublisherAcknowledgeSpec" })
// tag::clazz[]
@RabbitClient
export abstract class ProductClient {

    @Binding("product")
    sendPublisher(data: bytes): AsyncIterable<void> { return provided(); } // <1>

    @Binding("product")
    sendFuture(data: bytes): Promise<void> { return provided(); } // <2>
}
// end::clazz[]
