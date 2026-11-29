package dev.stablecoin.agent.answering.application.config;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.apache.kafka.common.record.TimestampType;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Deserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.NestedRuntimeException;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.mock.MockProducerFactory;
import org.springframework.kafka.support.TopicPartitionOffset;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.transaction.CannotCreateTransactionException;

/**
 * The error handler as production builds it (#8 design D2–D4): only a {@link DeserializationException} is
 * dead-lettered, at once; anything else is retried and never recovered; a failed dead-letter send never skips the
 * record. A {@link MockProducer} stands in for Kafka.
 */
@ExtendWith(MockitoExtension.class)
class ConsumerErrorHandlingTest {

    private static final String SOME_GROUP = "answering";
    private static final String SOME_KEY = "some-key";
    private static final byte[] SOME_VALUE = "not json".getBytes(UTF_8);
    private static final int SOME_PARTITION = 2;
    private static final long SOME_OFFSET = 7L;
    private static final Deserializer<IngesterEvent> NEVER_CALLED = (topic, data) -> {
        throw new AssertionError("The event-id check fails first");
    };
    private static final TopicPartition SOURCE_PARTITION = new TopicPartition(SourceFetchFailed.TOPIC, SOME_PARTITION);
    // Spring Kafka's RecordInRetryException, which is not public: the record is sought back, not skipped.
    private static final String IN_RETRY = "Record in retry and not yet recovered";
    private static final InboxRetryProperties TEST_RETRY =
            new InboxRetryProperties(Duration.ofMillis(1), 2.0, Duration.ofMillis(2));

    @Mock
    private Consumer<?, ?> consumer;

    @Mock
    private MessageListenerContainer container;

    @Mock
    private KafkaAdmin kafkaAdmin;

    private SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
    }

    @Test
    void shouldDeadLetterDeserializationFailureAtOnce() {
        // given
        var producer = autoCompletingProducer();
        var errorHandler = errorHandler(producer);
        var expected = new Outcome(
                List.of(new DeadLetter(SourceFetchFailed.TOPIC + ".dlt", null, SOME_KEY, SOME_VALUE)), 1, 0);

        // when
        errorHandler.handleRemaining(poisonFailure(), List.of(poisonRecord()), consumer, container);

        // then
        assertThat(outcome(producer)).usingRecursiveComparison().isEqualTo(expected);
        then(consumer).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @ValueSource(classes = {CannotCreateTransactionException.class, ClassCastException.class})
    void shouldRetryAnyOtherFailureWithoutRecovering(Class<? extends RuntimeException> failureType) throws Exception {
        // given
        var producer = autoCompletingProducer();
        var errorHandler = errorHandler(producer);
        var failure = listenerFailure(failureType.getConstructor(String.class).newInstance("boom"));
        var record = record(null);
        var expected = new Outcome(List.of(), 0, 1);

        // when / then
        assertThatThrownBy(() -> errorHandler.handleRemaining(failure, List.of(record), consumer, container))
                .isInstanceOf(NestedRuntimeException.class)
                .hasMessage(IN_RETRY);
        assertThat(outcome(producer)).usingRecursiveComparison().isEqualTo(expected);
        then(consumer).should().seek(SOURCE_PARTITION, SOME_OFFSET);
    }

    // A limit on the backoff would recover the record once it ran out. In production that send fails, because a good
    // record's value is an event, not bytes; here the value is null, so a recovery would show in the history.
    @Test
    void shouldNeverRecoverRetriedRecordHoweverOftenItFails() {
        // given
        var attempts = 20;
        var producer = autoCompletingProducer();
        var errorHandler = errorHandler(producer);
        var failure = listenerFailure(new CannotCreateTransactionException("no connection"));
        var record = record(null);
        var expected = new Outcome(List.of(), 0, attempts);

        // when
        IntStream.range(0, attempts)
                .forEach(attempt -> assertThatThrownBy(
                                () -> errorHandler.handleRemaining(failure, List.of(record), consumer, container))
                        .isInstanceOf(NestedRuntimeException.class));

        // then
        assertThat(outcome(producer)).usingRecursiveComparison().isEqualTo(expected);
        then(consumer).should(times(attempts)).seek(SOURCE_PARTITION, SOME_OFFSET);
    }

    @Test
    void shouldKeepBackingOffWhenFailureChanges() {
        // given
        var errorHandler = errorHandler(autoCompletingProducer());
        var record = record(null);
        var failures = List.of(
                listenerFailure(new CannotCreateTransactionException("no connection")),
                listenerFailure(new IllegalStateException("rollback failed")));

        // when
        failures.forEach(failure -> assertThatThrownBy(
                        () -> errorHandler.handleRemaining(failure, List.of(record), consumer, container))
                .isInstanceOf(NestedRuntimeException.class));

        // then
        assertThat(errorHandler.deliveryAttempt(
                        new TopicPartitionOffset(SourceFetchFailed.TOPIC, SOME_PARTITION, SOME_OFFSET)))
                .isEqualTo(3);
    }

    @Test
    void shouldSeekBackWhenDeadLetterSendFails() {
        // given
        var producer = failingProducer();
        var errorHandler = errorHandler(producer);
        var expected = new Outcome(List.of(), 0, 1);

        // when / then
        assertThatThrownBy(() ->
                        errorHandler.handleRemaining(poisonFailure(), List.of(poisonRecord()), consumer, container))
                .isInstanceOf(NestedRuntimeException.class)
                .hasMessage(IN_RETRY);
        assertThat(outcome(producer)).usingRecursiveComparison().isEqualTo(expected);
        then(consumer).should().seek(SOURCE_PARTITION, SOME_OFFSET);
        then(kafkaAdmin).should().initialize();
    }

    // DefaultErrorHandler has no getter for maxRecoveryFailures, so this checks what a limit would change: after any
    // number of failed sends, the record is still sought back rather than skipped.
    @Test
    void shouldNeverSkipPoisonRecordAfterRepeatedSendFailures() {
        // given
        var attempts = 20;
        var producer = failingProducer();
        var errorHandler = errorHandler(producer);
        var expected = new Outcome(List.of(), 0, attempts);

        // when
        IntStream.range(0, attempts)
                .forEach(attempt -> assertThatThrownBy(() -> errorHandler.handleRemaining(
                                poisonFailure(), List.of(poisonRecord()), consumer, container))
                        .isInstanceOf(NestedRuntimeException.class)
                        .hasMessage(IN_RETRY));

        // then
        assertThat(outcome(producer)).usingRecursiveComparison().isEqualTo(expected);
        then(consumer).should(times(attempts)).seek(SOURCE_PARTITION, SOME_OFFSET);
    }

    private DefaultErrorHandler errorHandler(MockProducer<String, byte[]> producer) {
        var template = new DeadLetterKafkaTemplate(new MockProducerFactory<>(() -> producer));
        return ConsumerErrorHandling.errorHandler(template, kafkaAdmin, meterRegistry, TEST_RETRY);
    }

    private static MockProducer<String, byte[]> autoCompletingProducer() {
        return new MockProducer<>(true, null, new StringSerializer(), new ByteArraySerializer());
    }

    // A producer whose every send fails at once, as one does when the dead-letter topic is missing.
    private static MockProducer<String, byte[]> failingProducer() {
        var producer = autoCompletingProducer();
        producer.sendException = new UnknownTopicOrPartitionException("missing");
        return producer;
    }

    // What the error handler left behind: the copies Kafka accepted, and both counters.
    private Outcome outcome(MockProducer<String, byte[]> producer) {
        return new Outcome(
                producer.history().stream().map(DeadLetter::of).toList(),
                counter("sca.inbox.records.dead-lettered"),
                counter("sca.inbox.records.retried"));
    }

    private double counter(String name) {
        var counter =
                meterRegistry.find(name).tag("topic", SourceFetchFailed.TOPIC).counter();
        return counter == null ? 0.0 : counter.count();
    }

    // As the container hands it over: the value deserializer's failure, wrapped with the consumer group.
    private static ListenerExecutionFailedException poisonFailure() {
        return listenerFailure(new DeserializationException("bad value", SOME_VALUE, false, null));
    }

    private static ListenerExecutionFailedException listenerFailure(RuntimeException cause) {
        return new ListenerExecutionFailedException("Listener failed", SOME_GROUP, cause);
    }

    // What the production value deserializer leaves for a value it could not read: a null value, and the failure,
    // with the original bytes, in a header. Here the X-Event-Id check fails, before anything reads the value.
    private static ConsumerRecord<String, Object> poisonRecord() {
        var headers = new RecordHeaders();
        try (var deserializer = new ErrorHandlingDeserializer<>(new EventIdCheckingDeserializer(NEVER_CALLED))) {
            deserializer.deserialize(SourceFetchFailed.TOPIC, headers, SOME_VALUE);
        }
        return record(null, headers);
    }

    private static ConsumerRecord<String, Object> record(Object value) {
        return record(value, new RecordHeaders());
    }

    private static ConsumerRecord<String, Object> record(Object value, RecordHeaders headers) {
        return new ConsumerRecord<>(
                SourceFetchFailed.TOPIC,
                SOME_PARTITION,
                SOME_OFFSET,
                0L,
                TimestampType.CREATE_TIME,
                -1,
                -1,
                SOME_KEY,
                value,
                headers,
                Optional.empty());
    }

    private record Outcome(List<DeadLetter> deadLetters, double deadLettered, double retried) {}

    // The parts of a dead-letter copy this test owns; the kafka_dlt-* headers are Spring Kafka's.
    private record DeadLetter(String topic, Integer partition, String key, byte[] value) {
        static DeadLetter of(ProducerRecord<String, byte[]> record) {
            return new DeadLetter(record.topic(), record.partition(), record.key(), record.value());
        }
    }
}
