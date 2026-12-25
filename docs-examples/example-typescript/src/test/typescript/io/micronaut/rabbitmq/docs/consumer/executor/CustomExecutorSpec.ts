import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { eventually } from "../../Eventually";
import { ProductClient } from "./ProductClient";
import { ProductListener } from "./ProductListener";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "CustomExecutorSpec" })
@Property({ name: "micronaut.executors.product-listener.type", value: "FIXED" })
export class CustomExecutorSpec {
    @Inject private readonly productClient!: ProductClient;

    @Inject private readonly productListener!: ProductListener;

    @Test
    async testProductClientAndListener(): Promise<void> {
        const { productClient, productListener } = this;
        // tag::producer[]
        await productClient.send(new TextEncoder().encode("custom-executor-test"));
        // end::producer[]

        await eventually(() => productListener.messageLengths.length === 1);
        Assertions.assertEquals("custom-executor-test", productListener.messageLengths[0]);
    }
}
