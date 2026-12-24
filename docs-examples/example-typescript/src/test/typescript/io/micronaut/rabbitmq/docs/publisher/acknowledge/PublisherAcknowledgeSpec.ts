import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { eventually } from "../../Eventually";
import { ProductClient } from "./ProductClient";
import { ProductListener } from "./ProductListener";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "PublisherAcknowledgeSpec" })
export class PublisherAcknowledgeSpec {
    @Inject private readonly productClient!: ProductClient;

    @Inject private readonly productListener!: ProductListener;

    @Test
    async testPublisherAcknowledgement(): Promise<void> {
        const { productClient, productListener } = this;
        const body = new TextEncoder();
        // tag::producer[]
        for await (const nothing of productClient.sendPublisher(body.encode("publisher body"))) {
            throw new Error("Should never be called");
        }
        // the publish was acknowledged; an error would have been thrown

        await productClient.sendFuture(body.encode("future body"));
        // end::producer[]

        await eventually(() => productListener.messageLengths.length === 2);
        Assertions.assertEquals("11,14", [...productListener.messageLengths].sort().join());
    }
}
