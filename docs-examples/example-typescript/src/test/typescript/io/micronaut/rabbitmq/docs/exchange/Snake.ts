import { Serdeable } from "java:io.micronaut.serde.annotation";
import { Animal } from "./Animal";

@Serdeable
export class Snake extends Animal {
    constructor(name: string, readonly venomous: boolean) {
        super(name);
    }
}
