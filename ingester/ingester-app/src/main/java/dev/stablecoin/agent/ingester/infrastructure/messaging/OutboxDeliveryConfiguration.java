package dev.stablecoin.agent.ingester.infrastructure.messaging;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Binds the outbox delivery settings the handler sends with (#6 design D3). */
@Configuration
@EnableConfigurationProperties(OutboxDeliveryProperties.class)
class OutboxDeliveryConfiguration {}
