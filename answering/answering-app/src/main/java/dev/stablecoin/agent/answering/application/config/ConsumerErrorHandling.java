package dev.stablecoin.agent.answering.application.config;

import static lombok.AccessLevel.PRIVATE;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Duration;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.ConsumerAwareRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.RetryListener;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Builds the error handler every listener container in Answering runs on (#8 design D2–D4). It is the one place that
 * decides between dead-lettering a record and retrying it.
 *
 * <ul>
 *   <li>A {@link DeserializationException} marks a poison record: one that can't be read as an ingester event. It
 *       is sent at once to {@code <topic>.dlt}, with its original key, value bytes and headers, and counted.
 *   <li>Anything else is retried without limit, with a capped exponential backoff, and never dead-lettered: skipping
 *       it would let a later event for the same key overtake it (system design §3.1). Each failed attempt is logged
 *       and counted, so a stalled partition is noticed.
 *   <li>A failed dead-letter send never skips the record. It is logged and counted as a retry, and after a short
 *       pause the error handler seeks back and tries again, after asking {@link KafkaAdmin} to create any missing
 *       topic, so a dead-letter topic missing since startup heals itself.
 * </ul>
 */
@Slf4j
@NoArgsConstructor(access = PRIVATE)
final class ConsumerErrorHandling {

    static final String DEAD_LETTERED = "sca.inbox.records.dead-lettered";
    static final String RETRIED = "sca.inbox.records.retried";

    // The partitioner picks the dead-letter partition from the key, so its partition count is independent.
    private static final int ANY_PARTITION = -1;

    static DefaultErrorHandler errorHandler(
            KafkaOperations<String, byte[]> deadLetterTemplate,
            KafkaAdmin kafkaAdmin,
            MeterRegistry meterRegistry,
            InboxRetryProperties retry) {
        var errorHandler = new DefaultErrorHandler(
                deadLetterRecoverer(deadLetterTemplate, kafkaAdmin, meterRegistry, retry.initialInterval()),
                backOff(retry));
        // Replaces Spring Kafka's default list, so nothing but a poison record is ever recovered (design D2).
        errorHandler.setClassifications(Map.of(DeserializationException.class, false), true);
        errorHandler.setRetryListeners(retryLogger(meterRegistry));
        // One record, one backoff: during an outage the root cause flips between a failed rollback and a failed
        // connection, and Spring Kafka's default would restart the backoff at its first interval on every change.
        errorHandler.setResetStateOnExceptionChange(false);
        // A failed dead-letter send gets no backoff from the error handler; the recoverer pauses before rethrowing
        // (design D4). There is deliberately no setMaxRecoveryFailures: a limit would skip the poison record without
        // keeping it.
        errorHandler.setResetStateOnRecoveryFailure(true);
        return errorHandler;
    }

    private static ExponentialBackOff backOff(InboxRetryProperties retry) {
        var backOff = new ExponentialBackOff(retry.initialInterval().toMillis(), retry.multiplier());
        backOff.setMaxInterval(retry.maxInterval().toMillis());
        // Spring's defaults already, set so the intent is visible: a record is retried until it is recorded.
        backOff.setMaxAttempts(Long.MAX_VALUE);
        backOff.setMaxElapsedTime(Long.MAX_VALUE);
        return backOff;
    }

    private static ConsumerAwareRecordRecoverer deadLetterRecoverer(
            KafkaOperations<String, byte[]> deadLetterTemplate,
            KafkaAdmin kafkaAdmin,
            MeterRegistry meterRegistry,
            Duration sendFailurePause) {
        var publishing = new DeadLetterPublishingRecoverer(
                deadLetterTemplate,
                (record, exception) ->
                        new TopicPartition(record.topic() + DeadLetterKafkaTemplate.DEAD_LETTER_SUFFIX, ANY_PARTITION));
        // Waits for Kafka's acknowledgement and throws when the send fails, so a count means a kept copy.
        publishing.setFailIfSendResultIsError(true);
        return (record, consumer, exception) -> {
            try {
                publishing.accept(record, consumer, exception);
            } catch (RuntimeException ex) {
                counter(meterRegistry, RETRIED, record).increment();
                log.warn(
                        "Failed to dead-letter poison record {}-{}@{}; retrying, and the consumer waits",
                        record.topic(),
                        record.partition(),
                        record.offset(),
                        ex);
                createMissingTopics(kafkaAdmin);
                // A send can fail at once (a missing write permission, a copy too large), and the error handler
                // redelivers a poison record with no backoff, so without this the consumer thread would spin.
                pause(sendFailurePause);
                throw ex;
            }
            counter(meterRegistry, DEAD_LETTERED, record).increment();
            log.warn(
                    "Dead-lettered poison record {}-{}@{} to {}{}",
                    record.topic(),
                    record.partition(),
                    record.offset(),
                    record.topic(),
                    DeadLetterKafkaTemplate.DEAD_LETTER_SUFFIX,
                    exception);
        };
    }

    // A failure here must not hide the send failure, which is what the error handler acts on.
    private static void createMissingTopics(KafkaAdmin kafkaAdmin) {
        try {
            kafkaAdmin.initialize();
        } catch (RuntimeException ex) {
            log.warn("Could not create the missing dead-letter topics; the next attempt tries again", ex);
        }
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    // Spring Kafka also reports a poison record's single delivery here, just before recovering it; only retried
    // records are counted.
    private static RetryListener retryLogger(MeterRegistry meterRegistry) {
        return (record, exception, deliveryAttempt) -> {
            if (isPoison(exception)) {
                return;
            }
            counter(meterRegistry, RETRIED, record).increment();
            log.warn(
                    "Failed to record {}-{}@{} on attempt {}; retrying, and the consumer waits",
                    record.topic(),
                    record.partition(),
                    record.offset(),
                    deliveryAttempt,
                    exception);
        };
    }

    // The same cause traversal as the error handler's classification.
    private static boolean isPoison(Throwable exception) {
        for (var cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof DeserializationException) {
                return true;
            }
        }
        return false;
    }

    private static Counter counter(MeterRegistry meterRegistry, String name, ConsumerRecord<?, ?> record) {
        return meterRegistry.counter(name, "topic", record.topic());
    }
}
