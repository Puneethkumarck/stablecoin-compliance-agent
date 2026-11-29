package dev.stablecoin.agent.ingester.infrastructure.messaging;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Binds the settings the outbox handler sends with and measures stuck records by (#6 design D3, D4). */
@Configuration
@EnableConfigurationProperties(OutboxDeliveryProperties.class)
class OutboxDeliveryConfiguration {}
