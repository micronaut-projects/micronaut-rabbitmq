package io.micronaut.rabbitmq.docs.consumer.custom.`type`

import io.micronaut.context.annotation.Requires
// tag::imports[]
import io.micronaut.core.`type`.Argument
import io.micronaut.core.bind.ArgumentBinder.BindingResult
import io.micronaut.core.convert.{ArgumentConversionContext, ConversionError, ConversionService}
import io.micronaut.rabbitmq.bind.{RabbitConsumerState, RabbitHeaderConvertibleValues, RabbitTypeArgumentBinder}
import jakarta.inject.Singleton

import java.util.Optional
import scala.jdk.OptionConverters.*
// end::imports[]

@Requires(property = "spec.name", value = "ProductInfoSpec")
// tag::clazz[]
@Singleton // <1>
class ProductInfoTypeBinder(conversionService: ConversionService) // <3>
  extends RabbitTypeArgumentBinder[ProductInfo]: // <2>

  override val argumentType: Argument[ProductInfo] = Argument.of(classOf[ProductInfo])

  override def bind(context: ArgumentConversionContext[ProductInfo], source: RabbitConsumerState): BindingResult[ProductInfo] =
    Option(source.getProperties.getHeaders) match // <4>
      case None => BindingResult.empty()
      case Some(rawHeaders) =>
        val headers = RabbitHeaderConvertibleValues(rawHeaders, conversionService)
        val size = headers.get("productSize", classOf[String]).toScala // <5>
        val count = headers.get("x-product-count", classOf[Long]).toScala // <6>
        val isSealed = headers.get("x-product-sealed", classOf[Boolean]).toScala // <7>

        (count, isSealed) match
          case (Some(count), Some(isSealed)) if headers.getConversionErrors.isEmpty =>
            () => Optional.of(ProductInfo(size, count, isSealed)) // <8>
          case _ =>
            new BindingResult[ProductInfo]:
              override def getValue: Optional[ProductInfo] = Optional.empty()

              override def getConversionErrors: java.util.List[ConversionError] =
                headers.getConversionErrors // <9>
// end::clazz[]
