import { Serdeable } from "java:io.micronaut.serde.annotation";
import type { int } from "micronaut";
import { Animal } from "./Animal";

@Serdeable
export class Cat extends Animal {
    constructor(name: string, readonly lives: int) {
        super(name);
    }
}
