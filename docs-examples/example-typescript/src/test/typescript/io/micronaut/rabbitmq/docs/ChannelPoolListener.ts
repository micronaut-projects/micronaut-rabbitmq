// tag::clazz[]
import { Channel } from "java:com.rabbitmq.client";
import { ChannelPoolInitializer } from "java:io.micronaut.rabbitmq.connect";
import { Singleton } from "java:jakarta.inject";

@Singleton // <1>
export class ChannelPoolListener implements ChannelPoolInitializer { // <2>

    initialize(channel: Channel, name: string): void { // <3>
        // docs/quickstart
        const args = { "x-max-priority": 100 };
        channel.queueDeclare("product", false, false, false, args); // <4>

        // docs/exchange
        channel.exchangeDeclare("animals", "headers", false);
        channel.queueDeclare("snakes", false, false, false, {});
        channel.queueDeclare("cats", false, false, false, {});

        const catArgs = { "x-match": "all", animalType: "Cat" };
        channel.queueBind("cats", "animals", "", catArgs);

        const snakeArgs = { "x-match": "all", animalType: "Snake" };
        channel.queueBind("snakes", "animals", "", snakeArgs);
    }
}
// end::clazz[]
