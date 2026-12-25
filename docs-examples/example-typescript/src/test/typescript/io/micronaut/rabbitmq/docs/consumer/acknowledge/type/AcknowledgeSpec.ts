import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { eventually } from "../../../Eventually";
import { ProductClient } from "./ProductClient";
import { ProductListener } from "./ProductListener";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "AcknowledgeSpec" })
export class AcknowledgeSpec {
    @Inject private readonly productClient!: ProductClient;

    @Inject private readonly productListener!: ProductListener;

    @Test
    async testAckingWithAcknowledgement(): Promise<void> {
        const { productClient, productListener } = this;
        const body = new TextEncoder().encode("message body");
        // tag::producer[]
        await productClient.send(body);
        await productClient.send(body);
        await productClient.send(body);
        await productClient.send(body);
        // end::producer[]

        // the first message is rejected and re-queued
        await eventually(() => productListener.messageCount === 5);
        Assertions.assertEquals(5, productListener.messageCount);
    }
}
