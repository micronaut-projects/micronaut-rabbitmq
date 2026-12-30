import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { ProductClient } from "./ProductClient";

@MicronautTest({ environments: ["rabbitmq"] })
@Property({ name: "spec.name", value: "RpcUppercaseSpec" })
export class RpcUppercaseSpec {
    @Inject private readonly productClient!: ProductClient;

    @Test
    async testProductClientAndListener(): Promise<void> {
        const { productClient } = this;
        // tag::producer[]
        Assertions.assertEquals("RPC", await productClient.send("rpc"));

        const replies: string[] = [];
        for await (const reply of productClient.sendReactive("hello")) {
            replies.push(reply);
        }
        Assertions.assertEquals("HELLO", replies.join());
        // end::producer[]
    }
}
