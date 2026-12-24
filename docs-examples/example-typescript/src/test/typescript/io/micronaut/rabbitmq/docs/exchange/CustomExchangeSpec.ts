import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { eventually } from "../Eventually";
import { AnimalClient } from "./AnimalClient";
import { Cat } from "./Cat";
import { Snake } from "./Snake";
import { AnimalListener } from "./AnimalListener";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "CustomExchangeSpec" })
export class CustomExchangeSpec {
    @Inject private readonly animalClient!: AnimalClient;

    @Inject private readonly animalListener!: AnimalListener;

    @Test
    async testUsingACustomExchange(): Promise<void> {
        const { animalClient, animalListener } = this;
        await animalClient.send(new Cat("Whiskers", 9));
        await animalClient.send(new Cat("Mr. Bigglesworth", 8));
        await animalClient.send(new Snake("Buttercup", false));
        await animalClient.send(new Snake("Monty the Python", true));

        await eventually(() => animalListener.receivedAnimals.length === 4);
        Assertions.assertEquals(
            "Buttercup,Monty the Python,Mr. Bigglesworth,Whiskers",
            animalListener.receivedAnimals.map(animal => animal.name).sort().join()
        );
    }
}
