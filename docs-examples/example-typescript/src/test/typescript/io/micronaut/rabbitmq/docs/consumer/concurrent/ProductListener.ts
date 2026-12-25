import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { OneObject } from "java:io.micronaut.context.typescript";
import { Queue, RabbitListener } from "java:io.micronaut.rabbitmq.annotation";
import { Singleton } from "java:jakarta.inject";
import { Thread } from "java:java.lang";
import type { bytes } from "micronaut";
// end::imports[]

@Requires({ property: "spec.name", value: "ConcurrentSpec" })
// tag::clazz[]
@OneObject
@Singleton
export class ListenerThreads {
    readonly names: string[] = [];

    add(name: string): void {
        this.names.push(name);
    }
}

// end::clazz[]
@Requires({ property: "spec.name", value: "ConcurrentSpec" })
// tag::clazz[]
@RabbitListener
export class ProductListener {

    constructor(private readonly threads: ListenerThreads) {
    }

    @Queue({ value: "product", numberOfConsumers: "5" }) // <1>
    receive(data: bytes): void {
        this.threads.add(Thread.currentThread().getName()); // <2>
    }
}
// end::clazz[]
