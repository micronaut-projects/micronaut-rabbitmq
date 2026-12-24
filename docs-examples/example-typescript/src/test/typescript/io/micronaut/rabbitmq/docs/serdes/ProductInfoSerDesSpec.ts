import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { eventually } from "../Eventually";
import { ProductClient } from "./ProductClient";
import { ProductInfo } from "./ProductInfo";
import { ProductListener } from "./ProductListener";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "ProductInfoSerDesSpec" })
export class ProductInfoSerDesSpec {
    @Inject private readonly productClient!: ProductClient;

    @Inject private readonly productListener!: ProductListener;

    @Test
    async testUsingACustomSerDes(): Promise<void> {
        const { productClient, productListener } = this;
        // tag::producer[]
        await productClient.send(new ProductInfo("small", 10, true));
        await productClient.send(new ProductInfo("medium", 20, true));
        await productClient.send(new ProductInfo(null, 30, false));
        // end::producer[]

        await eventually(() => productListener.messages.length === 3);
        Assertions.assertEquals(
            "medium|20|true,null|30|false,small|10|true",
            productListener.messages.map(info => `${info.size}|${info.count}|${info.sealed}`).sort().join()
        );
    }
}
