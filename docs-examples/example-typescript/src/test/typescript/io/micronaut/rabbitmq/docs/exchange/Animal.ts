import { Serdeable } from "java:io.micronaut.serde.annotation";

@Serdeable
export abstract class Animal {
    constructor(readonly name: string) {
    }
}
