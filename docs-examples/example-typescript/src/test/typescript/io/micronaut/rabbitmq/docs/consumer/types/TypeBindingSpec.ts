import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { eventually } from "../../Eventually";
import { ProductClient } from "./ProductClient";
import { ProductListener } from "./ProductListener";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "TypeBindingSpec" })
export class TypeBindingSpec {
    @Inject private readonly productClient!: ProductClient;

    @Inject private readonly productListener!: ProductListener;

    @Test
    async testBindingByType(): Promise<void> {
        const { productClient, productListener } = this;
        const body = new TextEncoder();
        // tag::producer[]
        await productClient.send(body.encode("body"), "text/html");
        await productClient.send(body.encode("body2"), "application/json");
        await productClient.send(body.encode("body3"), "text/xml");
        // end::producer[]

        await eventually(() => productListener.messages.length === 3);
        Assertions.assertEquals(
            "exchange: [], routingKey: [product], contentType: [application/json]\n" +
            "exchange: [], routingKey: [product], contentType: [text/html]\n" +
            "exchange: [], routingKey: [product], contentType: [text/xml]",
            [...productListener.messages].sort().join("\n")
        );
    }
}
