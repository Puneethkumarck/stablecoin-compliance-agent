package dev.stablecoin.agent.answering.infrastructure.persistence;

import static dev.stablecoin.agent.answering.domain.model.InboxEventFixtures.SOME_INBOX_EVENT;
import static org.assertj.core.api.Assertions.assertThat;

import dev.stablecoin.agent.answering.FullContextIntegrationTest;
import dev.stablecoin.agent.answering.InboxRows;
import dev.stablecoin.agent.answering.InboxRows.InboxRow;
import dev.stablecoin.agent.answering.domain.model.InboxEvent;
import dev.stablecoin.agent.answering.domain.port.InboxRepository;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** The inbox port against the migrated table. Each test records its own event id, so rows never collide. */
class JpaInboxRepositoryAdapterIT extends FullContextIntegrationTest {

    @Autowired
    private InboxRepository inboxRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    private InboxRows inboxRows;

    @BeforeEach
    void setUp() {
        inboxRows = new InboxRows(jdbcTemplate, jsonMapper);
    }

    @Test
    void shouldRecordEventAsOneRow() {
        // given
        var event = freshEvent();
        var expected = new Outcome(true, List.of(rowOf(event)));

        // when
        var recorded = record(event);

        // then
        var actual = new Outcome(recorded, inboxRows.byEventId(event.eventId()));
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldSkipEventIdAlreadyRecorded() {
        // given
        var event = freshEvent();
        record(event);
        var redelivery = event.toBuilder().partition(2).offset(99L).build();
        var expected = new Outcome(false, List.of(rowOf(event)));

        // when
        var recorded = record(redelivery);

        // then
        var actual = new Outcome(recorded, inboxRows.byEventId(event.eventId()));
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private boolean record(InboxEvent event) {
        return Boolean.TRUE.equals(transactionTemplate.execute(status -> inboxRepository.recordIfAbsent(event)));
    }

    private static InboxEvent freshEvent() {
        return SOME_INBOX_EVENT.toBuilder().eventId(UUID.randomUUID()).build();
    }

    private static InboxRow rowOf(InboxEvent event) {
        return new InboxRow(
                event.eventId(),
                event.topic(),
                event.recordKey(),
                event.eventType(),
                event.partition(),
                event.offset(),
                (SourceFetchFailed) event.payload(),
                event.receivedAt());
    }

    private record Outcome(boolean recorded, List<InboxRow> rows) {}
}
