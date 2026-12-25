import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import { Animal } from "./Animal";
import { Cat } from "./Cat";
import { Snake } from "./Snake";
// end::imports[]

@Requires({ property: "spec.name", value: "CustomExchangeSpec" })
// tag::clazz[]
@OneObject
@RabbitListener // <1>
export class AnimalListener {
    readonly receivedAnimals: Animal[] = [];

    @Queue("cats") // <2>
    receiveCat(cat: Cat): void { // <3>
        this.receivedAnimals.push(cat);
    }

    @Queue("snakes") // <2>
    receiveSnake(snake: Snake): void { // <3>
        this.receivedAnimals.push(snake);
    }
}
// end::clazz[]
