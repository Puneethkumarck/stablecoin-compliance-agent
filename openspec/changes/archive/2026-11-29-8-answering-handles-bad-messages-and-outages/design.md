# Design

## Context

- **What #7 left:**
  - `KafkaConsumerConfiguration` (`application/config`) sets Boot's consumer factory's deserializers through a `DefaultKafkaConsumerFactoryCustomizer`. Both are `ErrorHandlingDeserializer`s: one over `StringDeserializer` for the key, one over `JacksonJsonDeserializer` for the value. A type resolver accepts only `IngesterEvent`'s permitted subclasses.
  - `SourceFetchFailedListener` (`application/stream`) reads `X-Event-Id` and throws `IllegalArgumentException` when it is missing. `UUID.fromString` throws the same exception when it is malformed.
  - The listener container runs on Spring Kafka's default `DefaultErrorHandler`. It retries 9 times with no backoff, then logs and skips, and it skips a `DeserializationException` at once.
  - Answering has no producer, and Boot's auto-configured `KafkaTemplate` is unused.
- **Test infrastructure:**
  - One PostgreSQL container and one Kafka container are shared per JVM, with topic auto-creation off.
  - `FullContextIntegrationTest` creates `source.fetch-failed` with 3 partitions before any context starts.
  - Several cached contexts can run at once, because `GlobalExceptionHandlerIT` imports a probe controller. All of them consume in group `answering` and share the `answering_test` database.
  - `FreshDatabaseContext` starts the application on a new database with extra properties, for example its own group id.
  - The ingester has `OutageKafka`, which is Kafka behind Toxiproxy. Answering has no outage fixture.
- **Ordering constraint:** records with one key stay in order on one partition (system design §3.1). If the error handler moved past a failing record, a later event for the same key would be recorded first.
- **Library facts:** checked in the 4.2.0 / 7.1.0 / 4.4.0 source jars during the proposal review.
  - kafka-clients never calls the value deserializer for a record whose value is null (`CompletedFetch`, line 329). Such a record reaches the listener with a null value, and no deserialization failure is reported for it.
  - `KafkaTemplate`'s only overridable send path is `doSend(ProducerRecord, Observation)`. `execute` and `executeInTransaction` hand a raw producer to a callback.
  - `KafkaProperties.buildProducerProperties()` is deprecated for removal in Boot 4.2.

## Goals / Non-Goals

**Goals:**
- A single path that decides between dead-lettering and retrying, that every later listener inherits with no code of its own.
- Every dead-lettered record is kept byte for byte, so it can be inspected or replayed later.
- A failure that is being retried shows on every attempt, as a log line and a counter.

**Non-Goals:**
- A replay tool, consumer-lag and inbox-depth metrics, and Stage 2 access control (see the proposal).
- A domain port for dead-lettering. It is transport plumbing reached only by the error handler, and no domain code calls it (D5).

## Decisions

### D1. Poison is detected before the domain, as a `DeserializationException`
Every poison record ends up as a `DeserializationException`, the one non-retryable type (D2). Detection happens in two places, because a null value never reaches the deserializer.

- **In the value deserializer**, for a record that has value bytes. The deserializer checks `X-Event-Id` before it deserializes the value. A missing header, or a value that isn't a UUID, throws a `SerializationException`. `ErrorHandlingDeserializer` turns that into a `DeserializationException` that carries the original bytes, exactly as for a bad value or a type outside the contract. The dead-letter copy then has the original value bytes.
- **At the top of the listener**, for a record whose value is null. kafka-clients skips the deserializer entirely for a null value (Context).
  - The listener throws `DeserializationException` itself, with null data, for a null value. It also turns a bad header into the same exception. The deserializer catches that first, so this is a defence for a consumer set up without the check, and a unit test covers it.
  - Its dead-letter copy is a tombstone with the original key and headers, which is still the original record.
  - Without this guard, a null value would throw a retryable exception and stall its partition forever under D3.
- **The event-id helper.** One public final class, `EventIdHeader`, in `application/stream`, parses the event id from a record's headers. Both the deserializer check (in `application/config`) and the listener use it, so the two packages need a public type. It throws `SerializationException` for a missing or non-UUID header.
- **Why this placement:**
  - The value deserializer is the only place that still has the original bytes, so a bad header on a real value is copied byte for byte.
  - It matches ADR 0022 and §3.1, that only messages that can't be deserialized are dead-lettered: a record without a usable event id, or without a value, can't be read as an event.
- **Rejected:**
  - **A dedicated listener-thrown exception for the header case.** The value is already deserialized by then, so the copy would have to be re-serialized, which needs a second serializer on the producer.
  - **A `RecordInterceptor`.** It would be a third mechanism for a case the listener guard already covers.

### D2. Exactly one non-retryable exception
A `DefaultErrorHandler` bean is picked up by Boot's listener container factory configurer. It replaces the default classifications with `setClassifications(Map.of(DeserializationException.class, false), true)`, so `DeserializationException` is the only non-retryable exception.

- **Why replace the defaults:** Spring Kafka 4.2's default list has six non-retryable entries:
  - `DeserializationException`
  - `MessageConversionException`
  - `ConversionException`
  - `MethodArgumentResolutionException`
  - `NoSuchMethodException`
  - `ClassCastException`

  With a dead-letter recoverer attached, the last five would be dead-lettered, which the ticket forbids. A bug that throws one of them stalls its partition and is visible on every attempt (D3). That is the right outcome, because skipping the record would let a later event overtake it.
- **Confirmed in source:**
  - `setClassifications(..., true)` drops the default list.
  - The exception matcher traverses causes, after the `ListenerExecutionFailedException` wrapper has been removed.
  - A `DeserializationException` thrown by the listener (D1) is therefore matched like one from the deserializer.

### D3. Retry without limit, with a capped exponential backoff, visible on every attempt
- **Backoff:** an `ExponentialBackOff` with these settings, bound from a properties record under `sca.inbox.retry`:
  - `initial-interval`: 1 s
  - `multiplier`: 2
  - `max-interval`: 60 s

  Spring Framework 7.1 defaults `maxAttempts` and `maxElapsedTime` to `Long.MAX_VALUE`. They are still set explicitly, so the intent is visible in code.
- **Decided (2026-11-29, owner delegated):** the outbox's values. A 1 s start retries a brief blip quickly. Doubling up to 60 s keeps a long outage to about one attempt a minute.
- **Constraint:** the cap must stay below the consumer's `max.poll.interval.ms` (Kafka's default, 5 minutes), because the error handler sleeps on the consumer thread between attempts. Tests read the config keys as raw strings (learning.md), and the integration tests shorten the intervals.
- **Visible retries:** a `RetryListener` on the error handler handles each failed delivery attempt of a retryable record. It logs at `WARN` with the topic, partition, offset, attempt number and exception, and it increments `sca.inbox.records.retried{topic}`.
  - A stalled partition is noticed rather than retried silently, which is the consumer's counterpart of the outbox's stuck-record alert.
  - The outage test uses the counter to prove that retries really happened (D7).
- **One record, one backoff (found during apply):** `setResetStateOnExceptionChange(false)`. During a database outage the root cause flips between a failed rollback and a failed connection, and Spring Kafka's default restarts the backoff at its first interval on every change, so it would never grow toward the cap. `ConsumerErrorHandlingTest.shouldKeepBackingOffWhenFailureChanges` covers it.
- **Why no limit:** the ticket requires it. A record that gave up would let later events for the same Instrument overtake it, which is the same reasoning that gives the outbox no retry limit.

### D4. The dead-letter recoverer, counter and topic
- **Recoverer:**
  - A `DeadLetterPublishingRecoverer` on the dead-letter template (D5).
  - Its destination resolver is `topic + ".dlt"`, partition `-1`, so the producer's partitioner picks the partition from the key. The topic's partition count is then independent of the source topic's.
  - The copy keeps the original key, the original value bytes (taken from the `DeserializationException`, or null for a tombstone), the original headers, including `X-Event-Id` when present, and the recoverer's `kafka_dlt-*` headers. Those headers include the original consumer group, which the tests rely on (D7).
- **Counter:**
  - Named `sca.inbox.records.dead-lettered`, tagged `topic=<source topic>`.
  - It is incremented by a thin `ConsumerAwareRecordRecoverer` that passes the consumer through to the publishing recoverer, and counts only after that recoverer returns. It therefore counts only copies Kafka acknowledged.
  - **Decided (2026-11-29, owner delegated):** this name, which follows Micrometer's dot-separated lowercase convention and the existing `sca.<area>.records.<state>` shape (`sca.outbox.records.stuck`).
- **A failed dead-letter send:**
  - The recoverer waits for the send result and throws on failure.
  - The error handler rethrows, so the offset is not committed. It seeks back, and the next delivery tries to recover again.
  - `resetStateOnRecoveryFailure` means the error handler puts no backoff between recovery attempts. A send can fail at once (a missing write permission, or a copy too large once the `kafka_dlt-*` headers are added), so the recoverer pauses for `sca.inbox.retry.initial-interval` before it rethrows. Otherwise the consumer thread would spin. A timed-out send is paced by the producer's timeouts (D5) plus that pause.
  - Each failed send logs at `WARN` and increments `sca.inbox.records.retried{topic}`, so a poison record stuck on its dead-letter send is visible too. (Found in review, 2026-11-29.)
  - `maxRecoveryFailures` stays at its default (`Integer.MAX_VALUE`) and must never be set. A limit would skip the poison record without keeping it.
- **A missing dead-letter topic heals itself.** When a dead-letter send fails, the counting recoverer calls `KafkaAdmin.initialize()` before rethrowing. That creates any missing declared topic.
  - If Kafka was unreachable at startup, the topic is created on the first poison record after Kafka returns, and the next attempt succeeds.
  - This keeps user story 34, that a poison message never blocks a partition, without needing a restart.
  - A failure inside `initialize()` is logged and does not replace the original exception.
- **Topic:**
  - A `NewTopic` bean, `source.fetch-failed.dlt`, with 1 partition and 1 replica. Boot's `KafkaAdmin` creates it at startup.
  - These are placeholders like the ingester's: dead letters are rare, and order on the dead-letter topic doesn't matter.
  - The smoke check expects 1 partition.

### D5. One template, which sends only to `*.dlt`
- **The template:** a package-private `DeadLetterKafkaTemplate extends KafkaTemplate<String, byte[]>`.
  - It overrides `doSend(ProducerRecord, Observation)`, the path every `send*` method reaches, to throw `IllegalArgumentException` for a topic that doesn't end in `.dlt`. The throw happens before anything reaches the producer.
  - It overrides `execute` and `executeInTransaction` to throw `UnsupportedOperationException`, because they hand out the raw producer.
- **Producer settings:**
  - Boot's own `ProducerFactory` is kept, so `spring.kafka.*` and `KafkaConnectionDetails` still apply. Its serializers are set through a `DefaultKafkaProducerFactoryCustomizer`, as #7 does for the consumer: `StringSerializer` for the key and `ByteArraySerializer` for the value.
  - The deprecated `buildProducerProperties()` is not used.
- **Producer timeouts** (`spring.kafka.producer.*`), set explicitly like the ingester's (§3.1):
  - `max.block.ms`: 3 s
  - `request.timeout.ms`: 4 s
  - `delivery.timeout.ms`: 5 s

  A failed dead-letter attempt therefore takes seconds rather than the client's default of about two minutes, well below `max.poll.interval.ms`.
- **Boot backs off:** defining a `KafkaTemplate` bean stops Boot from auto-configuring its own. The context then has no general-purpose template, only Boot's producer factory, which nothing else uses.
- **Where it lives:** in `application/config`, next to #7's consumer configuration, because the error handler is its only user.
- **Rejected alternatives:**
  - An `infrastructure` adapter behind a domain port. No domain code dead-letters anything, and a port would invite a domain caller to do so.
  - A `ProducerInterceptor` that rejects other topics. Kafka logs and swallows exceptions thrown from `onSend`.

### D6. Docs
- **System design §18:** "Answering may only consume and read bundles" becomes "Answering may consume the event topics, create and produce to its own `*.dlt` topics, and read bundles". Stage 2 ACLs must match.
- **System design §3.1, consumer bullet:**
  - The kinds of poison record: undeserializable, null value, or a missing or non-UUID `X-Event-Id`.
  - Their copy, with its original bytes.
  - The two counters.
  - Every other failure is retried without limit with a capped backoff, and the partition waits. The error handler sleeps on the consumer thread, so every partition that consumer owns waits with it (found in review, 2026-11-29; with one listener thread that is all of a topic's partitions on that instance).
- **System design §3.4:** when Kafka is down, Answering's startup waits up to `KafkaAdmin`'s operation timeout (30 s) while it tries to create its dead-letter topic, then starts anyway.
- **`engineering-decisions.md`:** the outbox row's last sentence gets the same clarification. The observability row's "dead-letter counter on Answering" gains the retry counter.
- **`backend-patterns-template.md` §10:** "bounded retries" becomes "retries without limit, and dead-lettering only for records that can't be read as an event".
- **ADR 0022:** unchanged (see proposal).
- **C4 artifact:** read it during apply. If Answering's relation to Kafka says "consumes" only, add the `*.dlt` write and republish to the same link, as CLAUDE.md requires.

### D7. Tests
- **Pinning which context does the work.**
  - The cached contexts all consume in group `answering`, so a record sent by a test may be handled by a context the test can't see.
  - The poison-record and outage tests therefore run in a `FreshDatabaseContext` with its own group id.
  - They read the dead-letter topic with a raw consumer from the earliest offset up to a snapshot of the end offsets, filtered by the test's unique key and by `kafka_dlt-original-consumer-group` equal to that group id. Copies made by the cached contexts in group `answering` don't count.
- **Draining every partition.** A fresh group starts from earliest on all 3 partitions, and a sentinel proves only its own partition is drained. Before reading a counter, the test waits until the group's committed offsets equal the end offsets on every partition of `source.fetch-failed`, using `AdminClient`.
- **Poison-record IT** (`DeadLetterIT`, integration-test), parameterized over four kinds: undeserializable value, null value, missing `X-Event-Id`, non-UUID `X-Event-Id`.
  1. Start a fresh context and wait until its group is drained.
  2. Read the dead-letter counter, taking 0 when it isn't registered yet.
  3. Send the poison record, then a sentinel with the same key. Wait for the sentinel's row, then for the group to be drained again.
  4. Expect one dead-letter copy (key, value bytes or null, and the original `X-Event-Id` header), compared as one expected object. Expect no inbox row for the poison record, and the counter up by exactly one.

  JUnit runs these tests one at a time, so no other poison record arrives during step 3. This covers AC1 and AC2.
- **Database-outage IT** (`DatabaseOutageIT`, integration-test). This covers AC3.
  - **Departure from the ticket:** the ticket says the database is "paused". The test cuts the database's network instead, through Toxiproxy. A paused PostgreSQL hangs JDBC rather than failing it, so the retry path would never run (learning.md, from Kafka). The outcome the ticket asks for is unchanged.
  - **The outage fixture:** a new `OutagePostgres` test fixture, built like the ingester's `OutageKafka`: its own pgvector container behind Toxiproxy on a shared network, started once per JVM. The shared database is never cut.
  - **Starting the context:** `FreshDatabaseContext` gets a start method that creates the database through the outage server's direct address and points the application at the proxied address. The address is passed as its own value (learning.md).
  - **Test settings:** short retry intervals (`sca.inbox.retry.initial-interval=200ms`, `max-interval=1s`) and a short Hikari `connection-timeout`.
  - **Steps:**
    1. Start the context and wait for a sentinel's row.
    2. Cut the proxy and send a valid record with a unique key.
    3. While the proxy is cut, wait until `sca.inbox.records.retried{topic=source.fetch-failed}` has risen by at least 3. Check through the direct address that no row exists yet. Together these prove that the cut took effect and that retries happened.
    4. Restore the proxy in a `finally`.
    5. Once the row appears, assert through the direct address that there is exactly one row for the event id.
    6. Then assert that no dead-letter copy for that key came from this group.
- **Recovery-failure unit test:** the error handler and recoverer built as in production, with a template whose send fails and a mocked `KafkaAdmin`, handling a record that carries a `DeserializationException`. It asserts three things:
  - the consumer is sought back to that record's offset
  - the counter is unchanged
  - `KafkaAdmin.initialize()` was called
- **An attempt limit is caught by the unit test, not the outage IT (found during apply).** With a limit, the handler recovers the good record, but the dead-letter send fails, because its value is an event and the producer takes `byte[]`. The record is sought back and retried, so `DatabaseOutageIT` still passes. `ConsumerErrorHandlingTest.shouldNeverRecoverRetriedRecordHoweverOftenItFails` uses a null value, where a recovery succeeds, and fails with a limit.
- **Producer unit test:** `DeadLetterKafkaTemplate` on Spring Kafka's `MockProducerFactory`/`MockProducer`. It refuses `source.fetch-failed`, with nothing reaching the mock producer. It refuses `execute`. It sends to `source.fetch-failed.dlt`.
- **Context IT:**
  - The context's only `KafkaTemplate` refuses a non-`.dlt` topic.
  - `source.fetch-failed.dlt` exists on the test broker after startup. `FullContextIntegrationTest` never creates it, so only Answering can have created it.
- **Existing tests:** `SourceFetchFailedInboxIT.shouldNotRecordTypeOutsideContract` stays as it is. Those records now go to the dead-letter topic as well, and `DeadLetterIT` covers that.
- **Images:** Answering's `TestContainerSupport` gains `TOXIPROXY_IMAGE`, the same constant as the ingester's, and the `testcontainers-toxiproxy` test-fixtures dependency. Toxiproxy isn't in `compose.yaml`, so `ComposeImagesTest` is unchanged.

## Risks / Trade-offs

- **A bug can stall a partition until a fix is deployed.** For example, a listener that always throws. → This is intended: losing or reordering events is worse. Every attempt logs at `WARN` and increments the retry counter. Routing that counter to an alert is not assigned yet, the same as the outbox's.
- **When Kafka is down at startup, Answering's startup waits up to 30 s** for `KafkaAdmin` before it goes on. → It still starts and answers, so §3.4 holds, and §3.4 is updated to say so. The dead-letter topic is then created on the first poison record after Kafka returns (D4).
- **A dead-letter copy can be written twice** if the offset commit after it is lost. → Dead letters are at least once, and each copy carries the original `X-Event-Id` and offset headers, so duplicates are easy to spot.
- **The outage IT has its own PostgreSQL and Toxiproxy containers.** → They start once per JVM and only when that test runs, as the ingester's `OutageKafka` does.

## Migration Plan

There is no data migration and no new table. On deploy, Answering creates `source.fetch-failed.dlt` and starts using the new error handler. Rolling back restores #7's default handler, and an existing dead-letter topic is harmless.

## Open Questions

None. The owner delegated the three choices this plan first flagged (2026-11-29), and they are decided: the backoff values (D3), the counter name (D4), and reading ADR 0022 as covering the header and null-value cases, so the ADR stays as it is (proposal).
