import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { eventually } from "../Eventually";
import { ProductClient } from "./ProductClient";
import { ProductListener } from "./ProductListener";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "PropertiesSpec" })
export class PropertiesSpec {
    @Inject private readonly productClient!: ProductClient;

    @Inject private readonly productListener!: ProductListener;

    @Test
    async testPublishingAndReceivingProperties(): Promise<void> {
        const { productClient, productListener } = this;
        const body = new TextEncoder();
        // tag::producer[]
        await productClient.send(body.encode("body"));
        await productClient.sendAs("guest", "text/html", body.encode("body2"));
        await productClient.sendAs("guest", null, body.encode("body3"));
        // end::producer[]

        await eventually(() => productListener.messageProperties.length === 3);
        Assertions.assertEquals(
            "guest|application/json|myApp,guest|null|myApp,guest|text/html|myApp",
            [...productListener.messageProperties].sort().join()
        );
    }
}
