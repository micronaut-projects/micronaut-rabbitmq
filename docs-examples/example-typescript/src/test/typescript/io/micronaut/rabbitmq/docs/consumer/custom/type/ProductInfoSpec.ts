import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { eventually } from "../../../Eventually";
import { ProductClient } from "./ProductClient";
import { ProductListener } from "./ProductListener";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "ProductInfoSpec" })
export class ProductInfoSpec {
    @Inject private readonly productClient!: ProductClient;

    @Inject private readonly productListener!: ProductListener;

    @Test
    async testUsingACustomTypeBinder(): Promise<void> {
        const { productClient, productListener } = this;
        const body = new TextEncoder();
        // tag::producer[]
        await productClient.send(body.encode("body"));
        await productClient.sendWithSize("medium", 20, body.encode("body2"));
        await productClient.sendWithSize(null, 30, body.encode("body3"));
        // end::producer[]

        await eventually(() => productListener.messages.length === 3);
        Assertions.assertEquals(
            "medium|20|true,null|30|true,small|10|true",
            productListener.messages.map(info => `${info.size}|${info.count}|${info.sealed}`).sort().join()
        );
    }
}
