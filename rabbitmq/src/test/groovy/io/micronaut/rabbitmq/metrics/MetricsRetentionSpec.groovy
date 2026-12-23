package io.micronaut.rabbitmq.metrics

import com.rabbitmq.client.Connection
import io.micronaut.context.ApplicationContext
import io.micronaut.context.reload.BeanRetentionPolicy
import io.micronaut.core.io.socket.SocketUtils
import io.micronaut.rabbitmq.connect.ChannelPool
import spock.lang.Specification

/**
 * While the RabbitMQ metrics are collected, development mode does not retain the connection across a restart: it
 * records its metrics into the meter registry of the context that created it. No broker is needed: the connection
 * stays down.
 */
class MetricsRetentionSpec extends Specification {

    ApplicationContext applicationContext

    void cleanup() {
        applicationContext?.close()
    }

    private void startContext(Map<String, Object> config = [:]) {
        applicationContext = ApplicationContext.run([
                'rabbitmq.host'             : 'localhost',
                'rabbitmq.port'             : SocketUtils.findAvailableTcpPort(),
                'rabbitmq.connectionTimeout': 100,
                'spec.name'                 : 'MetricsRetentionSpec'
        ] + config, 'test')
    }

    void "in development mode with the RabbitMQ metrics collected, the connection is refused retention, and nothing else is"() {
        given:
        startContext(['micronaut.dev.enabled': true])

        when:
        List<BeanRetentionPolicy> policies = applicationContext.getBeansOfType(BeanRetentionPolicy).findAll { it instanceof RabbitMetricsRetentionPolicy }

        then:
        policies.size() == 1
        policies[0].decide(applicationContext.getBeanRegistration(Connection, null)) == BeanRetentionPolicy.Decision.REFUSE
        policies[0].decide(applicationContext.getBeanRegistration(ChannelPool, null)) == BeanRetentionPolicy.Decision.ABSTAIN
    }

    void "the policy exists in development mode only, and only while the RabbitMQ metrics are collected"() {
        when:
        startContext(config)

        then:
        !applicationContext.containsBean(RabbitMetricsRetentionPolicy)

        where:
        config << [
                [:],
                ['micronaut.dev.enabled': true, 'micronaut.metrics.binders.rabbitmq.enabled': false],
        ]
    }
}
