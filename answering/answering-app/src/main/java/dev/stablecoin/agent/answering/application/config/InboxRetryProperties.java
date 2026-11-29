package dev.stablecoin.agent.answering.application.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The backoff between attempts at a record the consumer failed to record for any reason other than it being a poison
 * record (#8 design D3). There is no attempt limit: the record is retried until it is recorded.
 *
 * @param initialInterval the wait before the second attempt
 * @param multiplier how much each wait grows over the one before
 * @param maxInterval the longest wait; it must stay below the consumer's {@code max.poll.interval.ms}, because the
 *     error handler waits on the consumer thread
 */
@ConfigurationProperties("sca.inbox.retry")
record InboxRetryProperties(Duration initialInterval, double multiplier, Duration maxInterval) {}
