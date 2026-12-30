import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { eventually } from "../../Eventually";
import { ProductClient } from "./ProductClient";
import { ListenerThreads } from "./ProductListener";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "ConcurrentSpec" })
@Property({ name: "micronaut.typescript.event-loops", value: "4" })
export class ConcurrentSpec {
    @Inject private readonly productClient!: ProductClient;

    @Inject private readonly listenerThreads!: ListenerThreads;

    @Test
    async testConcurrentConsumers(): Promise<void> {
        const { productClient, listenerThreads } = this;
        for (let i = 0; i < 20; i++) {
            await productClient.send(new TextEncoder().encode("body"));
        }

        await eventually(() => listenerThreads.names.length === 20);
        Assertions.assertTrue(new Set(listenerThreads.names).size > 1, listenerThreads.names.join());
    }
}
