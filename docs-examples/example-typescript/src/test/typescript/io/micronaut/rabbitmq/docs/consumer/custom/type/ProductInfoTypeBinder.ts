import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { ArgumentBinder } from "java:io.micronaut.core.bind";
import { ArgumentConversionContext, ConversionError, ConversionService } from "java:io.micronaut.core.convert";
import { Argument } from "java:io.micronaut.core.type";
import { RabbitConsumerState, RabbitHeaderConvertibleValues, RabbitTypeArgumentBinder } from "java:io.micronaut.rabbitmq.bind";
import { Singleton } from "java:jakarta.inject";
import { Boolean, Long, String } from "java:java.lang";
import { Optional } from "java:java.util";
import type { JavaList } from "micronaut";
import { ProductInfo } from "./ProductInfo";
// end::imports[]

@Requires({ property: "spec.name", value: "ProductInfoSpec" })
// tag::clazz[]
@Singleton // <1>
export class ProductInfoTypeBinder implements RabbitTypeArgumentBinder.Required<ProductInfo> { // <2>

    constructor(private readonly conversionService: ConversionService) { // <3>
    }

    argumentType(): Argument<ProductInfo> {
        return Argument.of(ProductInfo);
    }

    bind(context: ArgumentConversionContext<ProductInfo>, source: RabbitConsumerState) {
        const rawHeaders = source.getProperties().getHeaders(); // <4>
        if (rawHeaders === null) {
            return ArgumentBinder.BindingResult.empty();
        }

        const headers = new RabbitHeaderConvertibleValues(rawHeaders, this.conversionService);

        const size = headers.get("productSize", String).orElse(null); // <5>
        const count = headers.get("x-product-count", Long); // <6>
        const sealed = headers.get("x-product-sealed", Boolean); // <7>

        if (headers.getConversionErrors().isEmpty() && count.isPresent() && sealed.isPresent()) {
            return ArgumentBinder.BindingResult.converted(
                new ProductInfo(size, count.get(), sealed.get())); // <8>
        }
        return new ProductInfoErrors(headers.getConversionErrors()); // <9>
    }
}

export class ProductInfoErrors implements ArgumentBinder.BindingResult.Required<ProductInfo> {

    constructor(private readonly conversionErrors: JavaList<ConversionError>) {
    }

    getValue() {
        return Optional.empty<ProductInfo>();
    }

    getConversionErrors(): JavaList<ConversionError> {
        return this.conversionErrors;
    }
}
// end::clazz[]
