package dev.stablecoin.agent.ingester.infrastructure.messaging;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The settings and clock the outbox handler sends with and measures stuck records by (#6 design D3, D4). */
@Configuration
@EnableConfigurationProperties(OutboxDeliveryProperties.class)
class OutboxDeliveryConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
