plugins {
    id("io.micronaut.build.internal.java-base")
    // its tests drive the development reloader, so their coverage counts in the aggregated report Sonar reads
    id("io.micronaut.build.internal.quality-checks")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

dependencies {
    testImplementation(platform(mn.micronaut.core.bom))
    testImplementation(projects.micronautRabbitmq)
    testImplementation(mnSerde.micronaut.serde.jackson)
    // a test enables the RabbitMQ metrics on a restart
    testImplementation(mnMicrometer.micronaut.micrometer.core)
    testImplementation(mn.micronaut.dev.tck)
    // the reload harness compiles the application under test with the processors on the test classpath
    testImplementation(mn.micronaut.inject.java)
    testImplementation(projects.testSuiteUtils)
    testImplementation(platform(mnTest.boms.testcontainers))
    testImplementation(libs.testcontainers.rabbitmq)
    testImplementation(mnTest.junit.jupiter.api)
    testRuntimeOnly(mnTest.junit.jupiter.engine)
    testRuntimeOnly(mnTest.junit.platform.launcher)
    testRuntimeOnly(mnLogging.logback.classic)
}
