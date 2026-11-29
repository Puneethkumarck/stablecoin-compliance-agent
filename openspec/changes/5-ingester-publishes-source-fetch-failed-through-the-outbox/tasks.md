# Tasks

Work on `feature/5-ingester-publishes-source-fetch-failed-through-the-outbox`.

The integration tier needs Docker (OrbStack): check with `docker info`, and start it with `orb start`. Run Gradle with `DOCKER_HOST=unix://$HOME/.orbstack/run/docker.sock` (learnings).

The owner confirmed design D2, D3 and D4 on 2026-11-29.

## 1. Dependencies

- [x] 1.1 Add the dependencies:
  - the catalog: `namastack = "2.0.0"` and `namastack-outbox-starter-jdbc`, with a comment giving the date and the Maven Central check
  - `ingester-app` `implementation`: `libs.namastack.outbox.starter.jdbc` and `spring-boot-starter-kafka`
  - `ingester-app` `testFixturesApi`: `testFixtures(project(":ingester:ingester-api"))`, so every test tier gets the contract's fixtures, and `kafka-clients` for `KafkaTopicReader`. `integrationTestImplementation`: the namastack starter, `spring-kafka`, `spring-tx` and `jackson-databind`, which the tests use directly
  - a root `.gitattributes` with `ingester/ingester-api/src/testFixtures/resources/wire-format/** -text` (D10)

  Verify:
  - `./gradlew :ingester:ingester-app:dependencies --configuration runtimeClasspath` shows namastack 2.0.0 and Spring Kafka 4.2.0, and no `namastack-outbox-kafka`
  - `verifyModuleRules` passes in all four modules
  - `ingester-api` still has no Spring Boot module on its classpaths

## 2. Contract in `ingester-api` (D3, D4, D10)

- [x] 2.1 Unit (`ingester-api` `src/test`), test-first:
  - `OfficialSource` rejects a null or blank id, with a contextual message
  - `SourceFetchFailed.TOPIC` is `source.fetch-failed`
  - `SourceFetchFailed` implements `IngesterEvent`
  - `EventHeaders.EVENT_ID` is `X-Event-Id`

  Verify the tests fail first, then pass after 2.2.
- [x] 2.2 Add `IngesterEvent` (sealed), `SourceFetchFailed`, `OfficialSource` and `EventHeaders` in `dev.stablecoin.agent.ingester.api.event`, with no Spring or Jackson imports. Verify that 2.1 passes and `verifyModuleRules` stays green.
- [x] 2.3 Add the fixed `SOME_SOURCE_FETCH_FAILED` and `SOME_OFFICIAL_SOURCE` constants to `ingester-api` `src/testFixtures`. Then add `WireFormatFixtures.sourceFetchFailed()`, which returns a `WireRecord` read from `wire-format/source.fetch-failed/record.properties` and `value.json`.
  - Seed the files with the expected record: the topic, the key, a fixed `X-Event-Id` UUID, `__TypeId__` = the fully-qualified name of `SourceFetchFailed`, and the expected JSON.
  - The loader reads `value.json` as raw bytes, with no trimming, and returns every header in `record.properties`.
  - Unit-test the loader against those files.
  - `EventHeaders` documents that `X-Event-Id` is the UUID's standard text form in UTF-8 (D7).

  Verify the loader test passes.

## 3. Domain port and publisher (D6, D3)

- [x] 3.1 Add the domain port `EventPublisher` with `void publish(IngesterEvent event)` in `domain/port`. Verify the ArchUnit tests stay green.
- [x] 3.2 Unit, test-first, BDD Mockito with a mocked `Outbox`. `OutboxEventPublisher` must:
  - schedule `SOME_SOURCE_FETCH_FAILED` with key = the Official source id and a context holding one `eventId` that parses as a UUID
  - give two publishes different event ids
  - reject a null event

  Verify the tests fail first.
- [x] 3.3 Implement the package-private `OutboxEventPublisher` in `infrastructure/messaging`, with `@Transactional(propagation = MANDATORY)` and an exhaustive `switch` for the key. Verify 3.2 passes and the ArchUnit adapter rule stays green.

## 4. Kafka handler, serialization and topic (D5, D7, D8)

- [x] 4.1 Unit, test-first, with a mocked `KafkaTemplate`. `KafkaOutboxHandler` must:
  - send a `ProducerRecord` with the topic `source.fetch-failed`, the metadata key, the event as the value and an `X-Event-Id` header from the context, as UTF-8 text
  - rethrow when the send fails
  - rethrow and keep the interrupt flag when interrupted
  - rethrow when the 10 s timeout is reached

  Verify the tests fail first.
- [x] 4.2 Implement the package-private `KafkaOutboxHandler` with `@OutboxHandler(id = "kafka")`, and the package-private topic configuration (`NewTopic`, three partitions, one replica, commented as a placeholder). Verify 4.1 passes.
- [x] 4.3 Integration test, test-first: the `KafkaTemplate`'s value serializer is a `JacksonJsonSerializer` that uses the context's `JsonMapper` bean (D5). Then add the package-private producer configuration that builds the producer factory and template in code: `StringSerializer` for keys and `new JacksonJsonSerializer<>(jsonMapper)` from the injected bean for values, with type headers on. The value serializer is not set in YAML. Verify the test passes.

## 5. Outbox tables and configuration (D9, D11)

- [x] 5.1 Add `V2__5_create_outbox_tables.sql`: namastack 2.0.0's Postgres schema, with every table and index prefixed `ingester_` and no `IF NOT EXISTS`. Update `V1__3_baseline.sql`'s comment if it no longer holds. Verify `MigrationNamingTest` passes.
- [x] 5.2 In the main `application.yml`, set:
  - `namastack.outbox.jdbc.table-prefix: ingester_`
  - `schema-initialization.enabled: false`
  - `processing.delete-completed-records: true`
  - comments citing D2 that retries are left to #6

  In the test profile, set `polling.fixed.interval: 200ms`. Verify `IngesterApplicationIT` and `IngesterHealthIT` still pass.
- [x] 5.3 Add the fresh-database helper to the ingester's `testFixtures` (D9). It creates a database with a random name in the shared container, starts a context on it with `SpringApplicationBuilder` and the `test` profile, and on close shuts the context and drops the database. Verify with a short test that a database it created is gone after close.
- [x] 5.4 Integration test, test-first: start against an empty database (spec "Start against an empty database", D9). Use the helper. Assert the context is UP, the three `ingester_outbox_*` tables exist, `flyway_schema_history` records version 2, and no `ERROR` log from `io.namastack` or SQL errors appear across at least two polling cycles. Also assert that `outboxInstanceRegistry` depends on `flywayInitializer`, so the ordering 5.5 adds is observable. Verify it passes.
- [x] 5.5 Add the `DependsOnDatabaseInitializationDetector` for namastack's database-touching beans (`OutboxInstanceRegistry`, `PartitionCoordinator`, `OutboxProcessingScheduler`, `OutboxCompletionBatcher`), registered in `META-INF/spring.factories` (D9). Unit-test that it reports those bean types. Verify the unit test and 5.4 pass.
- [x] 5.6 Update `IngesterSchemaMigrationIT` so it still checks the baseline and also checks that migration 2 was applied. Verify that it passes.

## 6. Publishing integration tests (spec: event-publishing)

- [x] 6.1 Integration test: a committed publish reaches the topic. Publish inside a `TransactionTemplate` with a unique Official source, consume from the topic and keep only that key. Assert one record whose key, UUID `X-Event-Id`, header-name set (exactly `X-Event-Id` and `__TypeId__`), `__TypeId__` and value read back equal the expected values, checked with one recursive comparison. Assert that no second record arrives within the bounded wait. Verify that it passes.
- [x] 6.2 Integration test: a rolled-back publish leaves no outbox row (checked by key) and sends nothing within the 5 s wait. Verify that it passes.
- [x] 6.3 Integration test: publishing with no transaction fails with `IllegalTransactionStateException`, writes no row, and sends nothing within the 5 s wait. Verify that it passes.
- [x] 6.4 Integration test: the same event published in two committed transactions arrives as two records with different `X-Event-Id` values. Verify that it passes.
- [x] 6.5 Integration test: the `source.fetch-failed` topic exists with three partitions after startup, checked with `AdminClient`. Verify that it passes.
- [x] 6.6 Integration tests for completed rows, each on its own fresh database through the 5.3 helper (D11, D12):
  - with the default, a sent record's row is gone
  - with `delete-completed-records=false`, the row is kept with status `COMPLETED`

  Verify both pass.
- [x] 6.7 Integration test: the wire-format fixture (D10).
  - Read the end offsets, publish `SOME_SOURCE_FETCH_FAILED`, and consume from those offsets.
  - Compare the header-name set, the key, `__TypeId__` and the value bytes with `WireFormatFixtures.sourceFetchFailed()`, and check the `X-Event-Id` is a UUID.
  - On a mismatch, write the live record to `build/wire-format/` and fail.

  Update the seeded fixture from 2.3 with the real bytes if they differ, and review the diff. Verify the test passes with the committed fixture.

## 7. Docs

- [x] 7.1 PRD §9: replace the namastack row with **2.0.0** (released 2026-11-20, checked 2026-11-29). Record how each of the three checks was confirmed: Boot 4.2.0 in the module metadata, `max-retries` with no upper bound used as `Integer.MAX_VALUE` per D2, and `stop-on-first-failure` with the poll query. Add Spring Kafka's `JacksonJsonSerializer` to the Boot-managed notes if it helps. Verify the row reads correctly.
- [x] 7.2 System design §3.1: replace "Versions to confirm on Maven Central…" with the pinned 2.0.0. Note that the outbox tables follow the 2.0.0 schema, that the outbox is explicitly ordered after Flyway (D9), and that no-limit retries are set as D2 describes. Check the C4 artifact (https://claude.ai/artifact/EWVZRBkTtqdFEqPCcgxmgL) for a namastack version, and republish it if it shows one. Verify the docs agree.
- [x] 7.3 Add a lesson to `docs/agents/learning.md` if apply hit anything that cost time, such as namastack 2.0.0 property names that differ from the ArcPay reference. Verify it follows the file's rules.

## 8. Final checks

- [x] 8.1 Run `./gradlew spotlessApply`, then `DOCKER_HOST=unix://$HOME/.orbstack/run/docker.sock ./gradlew build`. Verify `BUILD SUCCESSFUL`, and that the ingester's test counts went up by the new tests (learnings: check counts, not just success).
- [ ] 8.2 Add a check to `scripts/compose-smoke.sh` that `source.fetch-failed` exists on the Compose broker with three partitions, then run it. Verify every check passes, the ingester's health and the new topic check included.
- [x] 8.3 Run `openspec validate 5-ingester-publishes-source-fetch-failed-through-the-outbox --strict`. Verify that it passes.

## Workflow follow-up

- Open the PR with `/create-pr` (`Closes #5`).
- After review, archive with `/openspec-archive-change 5-ingester-publishes-source-fetch-failed-through-the-outbox` as the last commit on the branch.
