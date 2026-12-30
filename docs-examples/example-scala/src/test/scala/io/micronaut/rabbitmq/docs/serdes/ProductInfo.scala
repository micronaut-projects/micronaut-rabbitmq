package io.micronaut.rabbitmq.docs.serdes

// tag::clazz[]
case class ProductInfo(
  size: Option[String], // <1>
  count: Long, // <2>
  isSealed: Boolean // <3>
)
// end::clazz[]
