import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { AMQP, Channel, ReturnListener } from "java:com.rabbitmq.client";
import { ChannelInitializer } from "java:io.micronaut.rabbitmq.connect";
import { Singleton } from "java:jakarta.inject";
import type { bytes, int } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "MandatorySpec" })
// tag::clazz[]
@Singleton
export class MyReturnListener extends ChannelInitializer implements ReturnListener {

    override initialize(channel: Channel, name: string): void {
        channel.addReturnListener(this); // <1>
    }

    handleReturn(replyCode: int,
                 replyText: string,
                 exchange: string,
                 routingKey: string,
                 properties: AMQP.BasicProperties,
                 body: bytes): void {
        // <2>
    }
}
// end::clazz[]
