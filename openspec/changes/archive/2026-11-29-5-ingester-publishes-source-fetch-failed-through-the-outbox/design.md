# Design

## Context

- **The ingester has no domain code yet.** It has only the hexagonal package skeleton and ArchUnit rules from #4, an empty Flyway baseline (`V1__3_baseline.sql`), and a `spring.kafka.bootstrap-servers` entry that nothing reads.
- **Test infrastructure from #3 is already there.** `FullContextIntegrationTest` starts one PostgreSQL container and one Kafka container per JVM, with topic auto-creation off, and every cached context shares them.
- **The ArcPay reference describes namastack 1.6.0.** This change pins 2.0.0, so the property names, schema columns and indexes below come from the 2.0.0 jars, read on 2026-11-29. See proposal.md, Namastack check.

## Goals / Non-Goals

**Goals:**
- The shape every later ingester event plugs into: the event family, the key rules, topic resolution and the header names, with one event, `source.fetch-failed`, on it.
- A committed wire-format fixture that Answering's tests (#7) can replay byte for byte.

**Non-Goals:**
- Tuning retries or alerting (#6). Consuming (#7, #8). Any fetcher (E2).
- A shared publisher base class. ArcPay has one for five services; we have one publisher.

## Decisions

### D1. namastack 2.0.0, JDBC starter, our own Kafka handler
Pin `io.namastack:namastack-outbox-starter-jdbc:2.0.0` in the catalog, and add `spring-boot-starter-kafka` (Boot-managed).
- `namastack-outbox-kafka` stays off the classpath. The ticket asks for our own `@OutboxHandler`, which also keeps the topic, key and `X-Event-Id` rules in our code.
- The starter brings Kotlin stdlib and `tools.jackson` (Jackson 3), which Boot 4.2 already manages.
- *Alternative:* namastack 1.11.1. It is still the 1.x line, and nothing shows it was built against Boot 4.2.
- *Alternative:* the JPA starter. The ingester has no JPA yet, and JDBC is enough for the outbox.

### D2. "Unlimited" retries are `max-retries: 2147483647` (confirmed by the owner, 2026-11-29)
namastack 2.0.0 has no no-limit setting.
- **What it does:** a record gives up when `failureCount > maxRetries`. The property accepts any positive `int`, and exponential backoff saturates safely at its cap (`Math.pow` → `min(maxDelay)`).
- **The plan:** `max-retries: 2147483647` (`Integer.MAX_VALUE`). `failure_count` is an `INT`, so `failureCount > Integer.MAX_VALUE` can never be true, and a record never gives up. We say exactly that, and nowhere claim namastack has a no-limit setting.
- **Scope:** this change leaves namastack's retry defaults in place (3 retries, exponential backoff). #6 sets the production values and proves them.
- **Confirmed by the owner:** this counts as "retry without limit" under ADR 0022 and system design §3.1.
- *Alternative:* a custom `OutboxRetryPolicy` bean that returns `Integer.MAX_VALUE`. It is the same limit in more code.

### D3. A sealed event family in `ingester-api`, and a typed port
- **The family:** `ingester-api` declares `public sealed interface IngesterEvent permits SourceFetchFailed`. Each later event joins the `permits` list.
- **The port:** `EventPublisher.publish(IngesterEvent event)`, not ArcPay's `publish(Object)`. The domain can then publish only contract events, and the infrastructure picks the key and topic with an exhaustive `switch`, with no reflection.
  - Adding an event without a key or topic becomes a compile error, not a runtime `IllegalArgumentException`.
  - This narrows the ticket's `publish(event)`. Confirmed by the owner, 2026-11-29.
- **Keys** follow the ticket: the Official source for source events, the Official identifier for Instrument events and the rebuild id for rebuild events. Only the first is reachable now. The others are added to the `switch` with their events.
- **`TOPIC`:** each record keeps its `public static final String TOPIC` (system design §3.1), and the `switch` returns it.
- **One package:** `ingester-api` is not a named module, so every type the sealed interface permits must sit in `dev.stablecoin.agent.ingester.api.event`. Later events go there too.
- **Instrument and rebuild keys** are design only until those events arrive. The spec covers source events, the only ones that exist.
- *Alternative:* ArcPay's reflective key list and `TOPIC` lookup. It moves type errors to runtime for no gain in a single service.

### D4. Contract types (JSON shape confirmed by the owner, 2026-11-29)
In `dev.stablecoin.agent.ingester.api.event`:
- **`SourceFetchFailed`:** `record SourceFetchFailed(OfficialSource officialSource, Instant failedAt, String reason) implements IngesterEvent`, with `TOPIC = "source.fetch-failed"`.
  - The time field follows the reference's `{verb}At` convention.
  - `reason` is free text for the Daily summary. Nothing in the docs defines a closed set of reasons yet.
- **`OfficialSource`:** `record OfficialSource(String id)`, with a compact constructor that rejects null or blank. The id is a stable slug such as `eu-cellar`. The registry of sources arrives with E2.
- **`EventHeaders`:** `EVENT_ID = "X-Event-Id"`. The type header name `__TypeId__` belongs to Spring Kafka and is not repeated.
- **No annotations:** the contract stays free of Spring and Jackson, like `answering-api` (engineering-decisions, #4). Without `@JsonValue`, `OfficialSource` serializes as a nested object, for example `{"officialSource":{"id":"eu-cellar"},"failedAt":"…Z","reason":"…"}`. The sample is illustrative: the field order and exact bytes are whatever the fixture (D10) captures.
  - **Confirmed by the owner:** the nested object, not a bare string. The fixture freezes this shape.

### D5. Two serializations, one wire format, one mapper
Both serializations use Boot's auto-configured Jackson 3 `JsonMapper`, injected and never created with `new` (tech-stack §14.3). A later `spring.jackson.*` setting then changes the stored payload and the wire format together.
1. **Into the outbox:** namastack stores the event as JSON and records the type. Its `outboxPayloadSerializer(ObjectProvider<JsonMapper>)` already takes Boot's bean, so nothing is configured.
2. **Back out:** the poller reads it back into a `SourceFetchFailed` and passes it to the handler.
3. **Onto the wire:** the handler sends it through `KafkaTemplate<String, IngesterEvent>`, with `StringSerializer` for keys and Spring Kafka 4.2's `JacksonJsonSerializer` for values.
   - A package-private producer configuration builds the producer factory and template in code, with `new JacksonJsonSerializer<>(jsonMapper)` from the injected bean. The value serializer is not set through `spring.kafka.producer.value-serializer`, because Spring Kafka would then build its own mapper.
   - The deprecated `JsonSerializer` is not used.
   - Type headers stay on (the default), so `__TypeId__` carries the class's fully-qualified name, which Answering resolves against `ingester-api` (system design §3.1).
- **How it is checked:** the round trip is checked by reading the consumed value back into the event and comparing it with the original. The exact bytes are frozen by the fixture (D10).
- **Instants:** Jackson 3 writes `Instant` as ISO-8601 text by default.

### D6. Publisher
Package-private `OutboxEventPublisher implements EventPublisher` in `infrastructure/messaging`, with `@Transactional(propagation = MANDATORY)` on `publish`.
1. It checks that the event is not null.
2. It resolves the key (D3).
3. It mints `UUID.randomUUID()`.
4. It calls `outbox.schedule(event, key, Map.of("eventId", id))`.

The context key `eventId` is internal to the ingester, so it lives in the infrastructure, not in `ingester-api`.

### D7. Handler
Package-private `KafkaOutboxHandler` with one method, `@OutboxHandler(id = "kafka") void handle(IngesterEvent event, OutboxRecordMetadata metadata)`.
- **What it sends:** the topic comes from D3, the key from `metadata.getKey()`, and `X-Event-Id` from the context. The header value is the UUID's standard text form (`UUID.toString()`), encoded as UTF-8. `EventHeaders` documents this for consumers.
- **Send and failure:** it calls `send(record).get(10, SECONDS)`. Any failure is rethrown as an unchecked exception, so namastack records the failure and retries. On interruption it restores the interrupt flag and rethrows.
- **Why the fixed id:** namastack stores the handler id on every row. An explicit id keeps pending rows routable if the method is renamed.
- **Checked in the 2.0.0 jar:** handler matching walks the payload's supertypes and interfaces, so a handler typed on `IngesterEvent` receives `SourceFetchFailed`.

### D8. Topic declaration
A package-private `@Configuration` in `infrastructure/messaging` declares a `NewTopic` for `SourceFetchFailed.TOPIC` with three partitions and one replica. Boot's `KafkaAdmin` creates it at startup.
- **Placeholders:** both counts are recorded as such in the configuration and the docs. One replica matches the single local broker.

### D9. Outbox tables and Flyway ordering
- **The migration:** `V2__5_create_outbox_tables.sql` holds namastack 2.0.0's Postgres schema (`schema/postgres/outbox-tables.sql`), with every table and index name prefixed `ingester_` and `IF NOT EXISTS` dropped. Flyway owns the schema, so a clash should fail.
- **Configuration in the main `application.yml`, so every profile gets it:**
  - `namastack.outbox.jdbc.table-prefix: ingester_`
  - `namastack.outbox.jdbc.schema-initialization.enabled: false`
- **Explicit ordering:** a `DependsOnDatabaseInitializationDetector`, registered in `META-INF/spring.factories`, marks namastack's database-touching beans as depending on database initialization, so Boot orders them after Flyway. engineering-decisions (Flyway row) requires this for the namastack outbox. The beans are `OutboxInstanceRegistry`, `PartitionCoordinator`, `OutboxProcessingScheduler` and `OutboxCompletionBatcher`.
- **Why it is belt and braces:** in 2.0.0 those beans are all `SmartLifecycle` and do their work in `start()`, which already runs after every singleton, including Flyway's initializer. The explicit ordering keeps that true if a later namastack release moves work into a constructor or init callback.
- **The regression test:** it starts the application against a database newly created for that test. The shared container's main database is already migrated by earlier contexts, so it cannot show a race.
  - A reusable fresh-database helper in the ingester's `testFixtures` runs `CREATE DATABASE` with a random name in the shared container. The test starts the context on it with `SpringApplicationBuilder` and the `test` profile (management port 0), and captures the output.
  - It asserts health UP, the tables present, the migration recorded, and no `ERROR` from `io.namastack` or SQL state errors over a few polling cycles, and that `outboxInstanceRegistry` depends on `flywayInitializer`, which shows the detector took effect.
  - Afterwards it closes the context and drops the database.

### D10. Wire-format fixture
- **Where:** `ingester/ingester-api/src/testFixtures/`, so Answering can use it through `testFixtures(project(":ingester:ingester-api"))`, which the module rules allow. The ingester app is out of Answering's reach.
- **Files:** `wire-format/source.fetch-failed/record.properties` holds the topic, the key and every header the record carries (`X-Event-Id` and `__TypeId__`). `value.json` holds the value bytes exactly as sent.
  - Properties keep the loader on `java.util.Properties`, with no JSON library in the fixtures.
  - A new root `.gitattributes` marks `ingester/ingester-api/src/testFixtures/resources/wire-format/** -text`, so git never converts line endings. The loader reads `value.json` as raw bytes, with no trimming.
- **Loader:** `WireFormatFixtures.sourceFetchFailed()` returns `WireRecord(topic, key, headers, value)`, with headers as `Map<String, byte[]>`.
- **The fixed event:** `SOME_SOURCE_FETCH_FAILED` in the same fixtures is the fixture's event, with a fixed `Instant`, Official source and reason. Fixed values make the value bytes reproducible.
- **Stability:**
  - `X-Event-Id` is fresh on every publish, so the committed fixture holds one fixed UUID.
  - The integration test checks the live record's id is a UUID, that its set of header names equals the fixture's, and that the key, `__TypeId__` and value bytes match exactly.
  - Before publishing, the test reads the topic's end offsets and consumes from them, so earlier tests' records with the same key cannot be mistaken for this one.
  - On a mismatch it writes the live record to `build/wire-format/` and fails, so updating the fixture is a deliberate edit.

### D11. Completed records
- **Default:** the main `application.yml` sets `namastack.outbox.processing.delete-completed-records: true`. The 2.0.0 default is `false`.
- **In tests:** the completed-row tests each run on their own fresh database (the D9 helper), one with the default and one with `false`. All other tests run with the default.
- **Why a fresh database:** see D12. Those tests read outbox rows, and on the shared database another context's poller could drain them first.

### D12. Test isolation on the shared broker
- **Unique keys:** each integration test publishes with its own Official source id and keeps only its key. It reads the topic with `KafkaTopicReader`, which assigns every partition itself and starts from the end offsets it read before publishing. It joins no consumer group, so it has no group rebalance to wait for and no committed offsets to clean up.
- **Shared outbox tables:** every cached test context uses the same `ingester_test` database. Each live context registers its own namastack instance and takes a share of the partitions, so any context's poller may drain a row another context scheduled. Kafka-side assertions don't care which context sends the record. Assertions on outbox rows or completion settings do, so they run on a fresh database (D9 helper).
- **Polling interval:** the test profile sets `namastack.outbox.polling.fixed.interval` to 200 ms to keep the suite fast.
- **"Nothing arrives within a bounded wait"** polls for 5 s, about 25 polling cycles at 200 ms. That leaves a wide margin over the instance heartbeat and rebalance (5 s and 10 s defaults) for a newly started context.

## Risks / Trade-offs

- **[2.0.0 is a nine-day-old major release]** → the integration tests cover every behaviour we rely on, and if one fails, 1.11.1 is the fallback. Changing release would be raised before switching, because the Boot 4.2 build would then need its own check.
- **[The nested `OfficialSource` JSON is frozen by the fixture]** → the owner confirmed the shape (D4). Changing it later means a fixture update and a coordinated consumer change.
- **[Retries stay at the default of 3 until #6]** → there is no production caller before E2, and #6 is next on the frontier.
- **[Three partitions and one replica are guesses]** → both are recorded as placeholders. Repartitioning before any consumer depends on offsets is cheap.

## Migration Plan

This adds a migration only: `V2__5_create_outbox_tables.sql`. There is no deployed environment, so nothing needs rolling back. A local stack picks the tables up on its next start.

## Open Questions

- What should the stuck-record threshold be? #6 decides it with its alert.
