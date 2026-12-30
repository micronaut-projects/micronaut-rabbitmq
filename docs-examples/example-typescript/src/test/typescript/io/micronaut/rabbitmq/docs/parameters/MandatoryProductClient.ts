import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { Binding, Mandatory, RabbitClient } from "java:io.micronaut.rabbitmq.annotation";
import { provided, type bytes } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "MandatorySpec" })
// tag::clazz[]
@RabbitClient
export abstract class MandatoryProductClient {

    @Binding("product")
    @Mandatory // <1>
    send(data: bytes): Promise<void> { return provided(); }

    @Binding("product")
    sendWithFlag(@Mandatory mandatory: boolean, data: bytes): Promise<void> { return provided(); } // <2>
}
// end::clazz[]
