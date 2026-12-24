package io.micronaut.rabbitmq.docs.consumer.custom.annotation

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.core.bind.ArgumentBinder.BindingResult
import io.micronaut.core.convert.{ArgumentConversionContext, ConversionService}
import io.micronaut.rabbitmq.bind.{RabbitAnnotatedArgumentBinder, RabbitConsumerState}
import jakarta.inject.Singleton
// end::imports[]

@Requires(property = "spec.name", value = "DeliveryTagSpec")
// tag::clazz[]
@Singleton // <1>
class DeliveryTagAnnotationBinder(conversionService: ConversionService) // <3>
  extends RabbitAnnotatedArgumentBinder[DeliveryTag]: // <2>

  override def getAnnotationType: Class[DeliveryTag] = classOf[DeliveryTag]

  override def bind(context: ArgumentConversionContext[Object], source: RabbitConsumerState): BindingResult[Object] =
    val deliveryTag = source.getEnvelope.getDeliveryTag // <4>
    () => conversionService.convert(deliveryTag, context) // <5>
// end::clazz[]
