# Design

## Context

- **What Answering has now:**
  - the hexagonal package skeleton and ArchUnit rules (#4)
  - one migration, `V1__3_enable_vector_extension.sql`
  - the JDBC and Flyway starters
  - a `spring.kafka.bootstrap-servers` entry that nothing reads yet

  It has no JPA, no Spring Kafka and no domain code.
- **What #5 left for this change:**
  - the sealed `IngesterEvent` family, with `SourceFetchFailed` in `dev.stablecoin.agent.ingester.api.event`
  - `EventHeaders.EVENT_ID`
  - a wire-format fixture in `ingester-api`'s test fixtures (`WireFormatFixtures.sourceFetchFailed()` returns a `WireRecord` with topic, key, headers and value bytes), with its fixed event `SOME_SOURCE_FETCH_FAILED`

  The ingester serializes with Boot's Jackson 3 `JsonMapper` and Spring Kafka 4.2's `JacksonJsonSerializer`, with type headers on.
- **Shared test infrastructure (#3):**
  - One PostgreSQL container and one Kafka container per JVM, and topic auto-creation is off.
  - Every cached context in Answering's integration tests shares the `answering_test` database and the broker.
  - Only the ingester creates `source.fetch-failed` (#5, design D8), so in Answering's tests the topic does not exist unless the tests create it.

## Goals / Non-Goals

**Goals:**
- The consuming shape that every later ingester event plugs into: the listener, the deserializer, the inbox domain handler and port, and the `event_inbox` table.
- Proof against the real wire format, byte for byte, with no hand-written messages.

**Non-Goals:**
- Classifying failures, the dead-letter topic and the counter (#8).
- The loader and its columns (E2).
- A listener per event type. One listener per topic is added as each event arrives.

## Decisions

### D1. Dependencies
Add to `answering-app`:
- `spring-boot-starter-kafka`, Boot-managed and the same starter the ingester uses
- `spring-boot-starter-data-jpa`, which replaces the bare JDBC starter, because JPA brings JDBC with it
- test-only, through `testFixturesApi`, because the producer helper and the fresh-database helper live in Answering's test fixtures: `testFixtures(project(":ingester:ingester-api"))` and `org.apache.kafka:kafka-clients`
- integration-test only: `tools.jackson.core:jackson-databind` and `spring-tx`, because a test suite sees `implementation` dependencies only at runtime (learning.md)

The module rules allow the `ingester-api` test-fixtures dependency, and #5 placed the fixture there for this reason.

Configuration in the main `application.yml`:
- `spring.jpa.open-in-view: false`
- `spring.jpa.hibernate.ddl-auto: validate`

Each is required by engineering-decisions. The stale "Read by Spring Kafka once #7 adds it" comment is replaced.

### D2. Deserialization mirrors #5's serialization
A package-private `@Configuration` in `application/config` builds Answering's `ConsumerFactory<String, IngesterEvent>`:
- It starts from `KafkaProperties.buildConsumerProperties()`, so the bootstrap servers, group id and offset reset still come from `spring.kafka.*`.
- The value deserializer is an `ErrorHandlingDeserializer` wrapping `new JacksonJsonDeserializer<>(IngesterEvent.class, jsonMapper)`, built from Boot's injected `JsonMapper`. This mirrors #5's D5, so both sides share one mapper configuration. The deprecated `JsonDeserializer` is not used.
- **Which types are accepted:** a type resolver (`setTypeResolver`) decides, not trusted packages alone.
  - Spring Kafka 4.2's type mapper always trusts `java.lang` and `java.util` on top of anything added (`DefaultJacksonJavaTypeMapper`), so a trusted-packages list can't limit values to the contract.
  - The resolver reads `__TypeId__` and accepts only a name in `IngesterEvent.class.getPermittedSubclasses()`.
  - Any other name, or a missing header, throws inside the deserializer. `ErrorHandlingDeserializer` then reports a deserialization failure, which #8 sends to the dead-letter topic.
  - Trusted packages are still set to `IngesterEvent.class.getPackageName()`, as the ticket asks, but the resolver is what enforces the contract.
- The key deserializer is `ErrorHandlingDeserializer` over `StringDeserializer`.

**How it is wired:** a `DefaultKafkaConsumerFactoryCustomizer` bean sets the two deserializers on Boot's own consumer factory. Boot still builds that factory from `spring.kafka.*` and `KafkaConnectionDetails`, and its `kafkaListenerContainerFactory` uses it.
- *Alternative:* our own `ConsumerFactory<String, IngesterEvent>` bean.
  - Boot 4.2's container factory injects `ObjectProvider<ConsumerFactory<Object, Object>>` (`KafkaAnnotationDrivenConfiguration`), and a bean with those generics doesn't satisfy it.
  - The bean would still make Boot's own factory back off, so the listener would get String values.
  - #5's producer pattern worked only because the ingester builds its own `KafkaTemplate`.
- *Alternative:* setting the deserializers through `spring.kafka.consumer.*` properties. Spring Kafka would then build its own `JsonMapper`, so a later `spring.jackson.*` setting would change the producer but not the consumer.

### D3. Consumer group, offsets and commit order
- **Group:** `spring.kafka.consumer.group-id: answering`, one group for all of Answering (ticket, ArcPay §6).
- **Offset reset:** `spring.kafka.consumer.auto-offset-reset: earliest`. The Kafka default, `latest`, would make a new group skip every record published before its first assignment. On a fresh environment, events would then be lost, and the integration tests would be flaky.
- **Commits:** Spring Kafka's default `BATCH` ack mode with auto-commit off. The offset is committed after the listener returns, and so after the handler's transaction has committed. A crash in between redelivers the record, and D5 skips it. This is at-least-once delivery, made exact by the inbox.
- **No Kafka transactions.** Answering only consumes here, and the inbox insert is the idempotency boundary.

### D4. Listener, domain handler and model
- **Listener:** package-private `SourceFetchFailedListener` in `application/stream`, with `@KafkaListener(topics = SourceFetchFailed.TOPIC)` and `void onEvent(ConsumerRecord<String, IngesterEvent> record)`.
  - It reads `X-Event-Id` and parses it with `UUID.fromString` on its UTF-8 text, the form `EventHeaders` documents.
  - It builds a `RecordInboxEventCommand` and calls the handler. That is all it does.
  - Until #8, a missing or malformed header throws, and the default error handler applies (see Risks).
- **Domain**, in `domain/`:
  - `model/InboxEvent`: a record with `@Builder(toBuilder = true)` holding `eventId`, `topic`, `recordKey`, `eventType`, `partition`, `offset`, `payload` (an `IngesterEvent`) and `receivedAt`.
  - `model/RecordInboxEventCommand`: the same fields without `receivedAt`.
  - `port/InboxRepository.recordIfAbsent(InboxEvent)`: returns whether a row was inserted.
  - `handler/RecordInboxEventHandler.handle(RecordInboxEventCommand)`, with `@Transactional`:
    - It stamps `receivedAt` from an injected `Clock` and calls the port.
    - It returns the port's boolean: `true` when the event was recorded, `false` for a skipped duplicate, which it logs at debug level.
    - The listener ignores the result.
- **The `Clock`:** Answering's first `Clock` bean, `Clock.systemUTC()`, declared in `application/config`.
- **Event type:** the event record's simple class name (`SourceFetchFailed`), taken from the deserialized event's class.
  - *Alternative:* the raw `__TypeId__` value, which is the fully qualified class name. That would tie stored rows to the Java package layout of `ingester-api`.
  - *Alternative:* the topic, which is already its own column.
  - **Owner to confirm.**
- **Domain imports:** they stay within the allowed Spring packages (`stereotype`, `transaction`). `IngesterEvent` comes from `ingester-api`, which has no Spring.

### D5. Duplicate skipping is one statement
`InboxRepository` is implemented by a package-private `JpaInboxRepositoryAdapter` in `infrastructure/persistence`, over a package-private Spring Data `EventInboxJpaRepository`. Its one write method is a native `@Modifying` query:

```sql
INSERT INTO event_inbox (event_id, topic, record_key, event_type, kafka_partition, kafka_offset, payload, received_at)
VALUES (:eventId, :topic, :recordKey, :eventType, :partition, :offset, CAST(:payload AS jsonb), :receivedAt)
ON CONFLICT (event_id) DO NOTHING
```

The adapter returns `affectedRows == 1`.
- **Transactions:** the adapter method has no transaction of its own. A `@Modifying` query needs one, and it runs inside the handler's.
- **In the adapter IT:** the test calls the port inside a `TransactionTemplate`, so its rows are committed.

- **Why not `save()`:** with an assigned id, `save()` becomes `merge`. It runs a `SELECT`, then an `INSERT`, so two concurrent deliveries can both pass the check, and one of them fails on the unique constraint. engineering-decisions rejects application-level check-then-insert as prone to races.
- **Why not `@SQLInsert`:** the engineering-decisions UPSERT row names `@SQLInsert … ON CONFLICT DO UPDATE`. Here the conflict must do nothing, and Hibernate treats an insert that affects zero rows as a failed write unless its expectation is changed. `persist` would also still go through the entity lifecycle. A native statement says exactly what happens, so this departs from the UPSERT row on purpose. The row's own warning (never for Answer records) is unaffected.
- **The entity:** `EventInboxEntity` still exists, in `infrastructure/persistence`, so that `ddl-auto: validate` checks the table and E2's loader can read rows through JPA:
  - `@Id UUID eventId`, mapped to native `uuid` with Hibernate's default mapping
  - `@JdbcTypeCode(SqlTypes.JSON) String payload`
  - `@ToString(onlyExplicitlyIncluded = true)` on `eventId`
- **Payload serialization:** the adapter serializes the `IngesterEvent` with Boot's `JsonMapper`. The stored payload is therefore the contract's own JSON, re-serialized. `jsonb` normalizes key order and whitespace anyway, so keeping the raw bytes would buy nothing.
  - *Alternative:* passing the raw value bytes through as a `byte[]` deserializer. That would skip the contract-type check the ticket asks for, which is what lets #8 dead-letter poison messages.

### D6. The migration
`V2__7_create_event_inbox.sql`:

| Column | Type | Notes |
|---|---|---|
| `event_id` | `uuid` | primary key, so unique |
| `topic` | `text` | not null |
| `record_key` | `text` | not null |
| `event_type` | `text` | not null |
| `kafka_partition` | `integer` | not null |
| `kafka_offset` | `bigint` | not null |
| `payload` | `jsonb` | not null |
| `received_at` | `timestamptz` | not null |

- **Indexes:** none beyond the primary key. E2 adds the claim columns, and it will index them with the order it needs (`topic, kafka_partition, kafka_offset` or per key).
- **Column names:** `partition` and `offset` are SQL keywords, so the columns are prefixed with `kafka_`.
- *Alternative:* a surrogate `bigserial` id with a unique `event_id`. Nothing reads by a surrogate key, and E2 orders by partition and offset, which the ticket keeps for that reason. **Owner may prefer a surrogate key; flagged.**

### D7. Topics in Answering's tests
`TestContainerSupport` gains `createTopics(KafkaContainer, NewTopic...)`, which uses an `AdminClient`. `FullContextIntegrationTest`'s static block calls it right after `startAll`, before any context starts:
- `source.fetch-failed`
- three partitions and one replica, the same as the ingester's placeholder (#5, D8)

The topic comes from `SourceFetchFailed.TOPIC`.

In production and Compose, Answering does not create the ingester's topics, because the writer owns its topic (E1 spec). **Checked on 2026-11-29:** Answering was started in Compose without the ingester. Its consumer retried the unknown topic's metadata about once a second, logging `UNKNOWN_TOPIC_OR_PARTITION` warnings, and was assigned all three partitions 0.2 s after the ingester finished starting. Nothing here couples their start order. The Compose smoke check alone doesn't show this, because there the ingester usually creates the topic before Answering subscribes.

### D8. The tests
All of them are integration tests on `FullContextIntegrationTest`. They produce raw records through a plain `KafkaProducer<String, byte[]>` (String key, byte-array value), with the fixture's headers exactly as committed.

The expected row and the actual row are both built as a test record, `InboxRow(eventId, topic, recordKey, eventType, partition, offset, payload)`, with `payload` read back into a `SourceFetchFailed` through `JsonMapper`. One `usingRecursiveComparison()` compares them, ignoring `receivedAt`, which the handler unit test checks against a fixed `Clock`.
- *Why the payload is read back:* `jsonb` reorders keys, so comparing the fixture's string would fail for no reason.

1. **Replay (ticket AC1):**
   - Produce `WireFormatFixtures.sourceFetchFailed()` unchanged and take partition and offset from the producer's `RecordMetadata`.
   - Wait with Awaitility for the row with the fixture's fixed `X-Event-Id`.
   - Expected: that id, the topic, key `eu-cellar`, `SourceFetchFailed`, the partition and offset from the metadata, and `SOME_SOURCE_FETCH_FAILED`.
   - Only this test uses the fixture's fixed id, so no other test can produce its row.
2. **Duplicate (AC2):**
   - Produce the fixture's value and type header twice with one fresh `X-Event-Id` and a unique key.
   - Then produce a sentinel with the same key and another fresh id.
   - Records with one key stay in order on one partition, so once the sentinel's row appears, both earlier deliveries have been handled.
   - Then assert the rows for the repeated id: exactly one, equal to the expected row for the first delivery's offset.
   - Without the sentinel, the test could pass before the second delivery was ever consumed.
3. **Untrusted type (spec):**
   - The test is parameterized over two type headers:
     - a class outside every trusted package (`dev.stablecoin.agent.answering.AnsweringApplication`)
     - one that Spring Kafka trusts by default (`java.util.HashMap`), which is what a trusted-packages list alone would let through
   - Produce the fixture's value with that `__TypeId__` and a fresh event id, under a unique key.
   - Then produce a sentinel with the same key.
   - Once the sentinel's row appears, assert no row exists for the first record's id.
   - Until #8, Spring Kafka's default handler logs the deserialization failure and skips the record.
4. **Earliest offset (spec):**
   - Produce a record with a unique key first.
   - Then start a separate Answering context on a fresh database, with a fresh consumer group id, and assert the record's row appears in that database.
   - The fresh-database helper is a port of the ingester's `FreshDatabaseContext` (#5, D9) into Answering's test fixtures.
   - The shared context also consumes the record into the shared database, which is harmless.
5. **Migration (spec):** read `information_schema.columns` for `event_inbox` and compare the column names and types with the expected list. This extends `AnsweringSchemaMigrationIT`.
6. **Handler unit test:** BDD Mockito with a fixed `Clock`. The port receives the `InboxEvent` with `receivedAt` from the clock (`eqIgnoring` is not needed). This test checks that the received-at time is stamped.

**Shared contexts:** Answering already has more than one cached context: the base one and `GlobalExceptionHandlerIT`'s.
- Each one joins group `answering` and writes to `answering_test`, so rebalances can add latency. Awaitility waits up to 30 s to leave room for one.
- The assertions are per event id, and the sentinels rely on per-partition order, so the tests stay correct whichever context consumes a record.
- Every test except the replay uses its own keys and event ids, so the tests stay independent in any order.

**No truncation:** the epic's testing decisions truncate tables between test classes. This design relies on unique ids instead, on purpose, because a truncate would race the other contexts' listeners.

**The fresh-database context** passes `--server.port=0` along with the datasource and Kafka arguments. Answering's `application.yml` sets `server.port: 8080`, and `SpringApplicationBuilder` gets no random port.

### D9. The application-persistence architecture rule
`ArchitectureRules.applicationDoesNotUsePersistence(base)`, in both deployables:
- **What it forbids:** no class in `base.application..` depends on `jakarta.persistence..`, `java.sql..`, `org.springframework.jdbc..`, `org.springframework.data.repository..` or `org.springframework.data.jpa..`.
- **Empty case:** `allowEmptyShould(true)`, because the ingester's application layer is empty.
- **Negative fixtures:** `archfixture/applicationjdbc/application/ListenerUsingJdbc` (a `JdbcTemplate` field) and `archfixture/applicationjpa/application/ListenerUsingEntityManager` (an `EntityManager` field), in Answering. The ingester gets the JDBC one.
- **Test classpath:** `spring-jdbc` joins the `test` configuration, and `jakarta.persistence-api` is already there.

Why a new rule: the layered rule considers only dependencies between our own packages, so it would not catch a listener that writes to the database itself. This rule is what makes ticket AC3 ("the listener contains no persistence logic") a check rather than a review comment.

### D10. Docs
- **E1's "Done when"** in `docs/plan/epics.md` names the tested chain:
  - #5's `OutboxEventPublishingIT` publishes in a transaction
  - `SourceFetchFailedWireFormatIT` freezes the wire format
  - this change's replay test records it once in `event_inbox`
  - the Compose smoke check runs the whole stack
- **System design §3.1** already describes the consumer as built, so it needs no change. The §18 amendment belongs to #8.

## Risks / Trade-offs

- **[Until #8, a failing record is skipped after Spring Kafka's default handler gives up]** → The handler retries 9 times with no back-off, then logs the record and skips it. A poison message is skipped immediately. Either way the record is lost, which contradicts "nothing is ever lost" in E1, but only on this branch of the path: Answering has no producer of real traffic before E2. #8 replaces the handler and is the next ticket on this path.
- **[Re-serializing the payload]** → The stored JSON is the contract's JSON, not the producer's bytes. A field the consumer's `ingester-api` version doesn't know would be dropped. Both sides build from one Gradle build and one contract module (ADR 0019), so the versions can't differ in Stage 1.
- **[Simple class name as event type]** → Renaming an event record changes the stored type for new rows. Renaming a contract record is already a coordinated wire-format change (#5, D10).
- **[Unknown-topic warnings at start-up (D7)]** → If Answering starts first, it logs a metadata warning about once a second until the ingester creates the topic. This was checked, and it recovers within a second. The warnings are noise, not a failure, so `depends_on` is not needed.

## Migration Plan

This adds a migration only: `V2__7_create_event_inbox.sql`. There is no deployed environment, so nothing needs rolling back. A local stack picks the table up on its next start.

## Open Questions

None that change the plan. The owner should confirm D4 (event type value) and D6 (event id as primary key).
