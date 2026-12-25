import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { eventually } from "../Eventually";
import { ProductClient } from "./ProductClient";
import { ProductListener } from "./ProductListener";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "HeadersSpec" })
export class HeadersSpec {
    @Inject private readonly productClient!: ProductClient;

    @Inject private readonly productListener!: ProductListener;

    @Test
    async testPublishingAndReceivingHeaders(): Promise<void> {
        const { productClient, productListener } = this;
        const body = new TextEncoder();
        // tag::producer[]
        await productClient.send(body.encode("body"));
        await productClient.sendWithSize("medium", 20, body.encode("body2"));
        await productClient.sendWithSize(null, 30, body.encode("body3"));

        const headers = new Map<string, any>([["productSize", "large"], ["x-product-count", 40]]);
        await productClient.sendWithHeaders(headers, body.encode("body4"));
        // end::producer[]

        await eventually(() => productListener.messageProperties.length === 4);
        Assertions.assertEquals(
            "true|10|small,true|20|medium,true|30|null,true|40|large",
            [...productListener.messageProperties].sort().join()
        );
    }
}
