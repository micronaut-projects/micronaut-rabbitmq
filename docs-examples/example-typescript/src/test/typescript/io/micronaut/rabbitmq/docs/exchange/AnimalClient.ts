import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { MessageHeader } from "java:io.micronaut.messaging.annotation";
import { RabbitClient } from "java:io.micronaut.rabbitmq.annotation";
import { provided } from "micronaut";
import { Animal } from "./Animal";
// end::imports[]

@Requires({ property: "spec.name", value: "CustomExchangeSpec" })
// tag::clazz[]
@RabbitClient("animals") // <1>
export abstract class AnimalClient {

    sendAs(@MessageHeader animalType: string, animal: Animal): Promise<void> { return provided(); } // <2>

    send(animal: Animal): Promise<void> { // <3>
        return this.sendAs(animal.constructor.name, animal);
    }
}
// end::clazz[]
