package dev.stablecoin.agent.ingester.infrastructure.messaging;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How the outbox handler sends a record and when a failing one counts as stuck (design D3, D4).
 *
 * @param sendTimeout how long one synchronous send is waited for; the producer's {@code delivery.timeout.ms} must be
 *     shorter (design D2)
 * @param stuckAfter how long after it was published a record that is still failing raises the stuck-record alert
 */
@ConfigurationProperties("sca.outbox")
record OutboxDeliveryProperties(Duration sendTimeout, Duration stuckAfter) {}
