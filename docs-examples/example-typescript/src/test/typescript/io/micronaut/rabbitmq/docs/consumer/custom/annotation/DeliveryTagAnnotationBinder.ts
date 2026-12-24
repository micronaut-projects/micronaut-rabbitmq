import { Requires } from "java:io.micronaut.context.annotation";
// tag::imports[]
import { ArgumentConversionContext, ConversionService } from "java:io.micronaut.core.convert";
import { RabbitAnnotatedArgumentBinder, RabbitConsumerState } from "java:io.micronaut.rabbitmq.bind";
import { Singleton } from "java:jakarta.inject";
import type { JavaClass } from "micronaut";
import { DeliveryTag } from "./DeliveryTag";
// end::imports[]

@Requires({ property: "spec.name", value: "DeliveryTagSpec" })
// tag::clazz[]
@Singleton // <1>
export class DeliveryTagAnnotationBinder implements RabbitAnnotatedArgumentBinder.Required<typeof DeliveryTag> { // <2>

    constructor(private readonly conversionService: ConversionService) { // <3>
    }

    getAnnotationType(): JavaClass<typeof DeliveryTag> {
        return DeliveryTag;
    }

    bind(context: ArgumentConversionContext<any>, source: RabbitConsumerState) {
        const deliveryTag = source.getEnvelope().getDeliveryTag(); // <4>
        return () => this.conversionService.convert(deliveryTag, context); // <5>
    }
}
// end::clazz[]
