// tag::clazz[]
import type { long } from "micronaut";

export class ProductInfo {
    constructor(readonly size: string | null, // <1>
                readonly count: long, // <2>
                readonly sealed: boolean) { // <3>
    }
}
// end::clazz[]
