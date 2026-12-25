import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import { RabbitAcknowledgement } from "java:io.micronaut.rabbitmq.bind";
import type { bytes, int } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "AcknowledgeSpec" })
// tag::clazz[]
@OneObject
@RabbitListener
export class ProductListener {
    messageCount: int = 0;

    @Queue("product") // <1>
    receive(data: bytes, acknowledgement: RabbitAcknowledgement): void { // <2>
        const count = this.messageCount++;
        if (count === 0) {
            acknowledgement.nack(false, true); // <3>
        } else if (count > 3) {
            acknowledgement.ack(true); // <4>
        }
    }
}
// end::clazz[]
