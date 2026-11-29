# Tasks

## 1. Dependencies and configuration

- [x] 1.1 Add `spring-boot-starter-kafka` and `spring-boot-starter-data-jpa` to `answering-app`, replacing `spring-boot-starter-jdbc`. Add `testFixtures(project(":ingester:ingester-api"))` and `org.apache.kafka:kafka-clients` to `testFixturesApi`, `tools.jackson.core:jackson-databind` and `spring-tx` to `integrationTestImplementation`, and `spring-jdbc` to `testImplementation` (design D1, D9). Verify `./gradlew :answering:answering-app:dependencies --configuration runtimeClasspath` resolves, and that the module-rule tests still pass (`./gradlew :build-logic:test`, or whatever task runs the module rules).
- [x] 1.2 In the main `application.yml`, set `spring.jpa.open-in-view: false`, `spring.jpa.hibernate.ddl-auto: validate`, `spring.kafka.consumer.group-id: answering` and `spring.kafka.consumer.auto-offset-reset: earliest`, and replace the stale "#7 adds it" comment (D1, D3). Verify `AnsweringApplicationIT` still starts the context.

## 2. Architecture rule: no persistence in the application layer

- [x] 2.1 Test-first (unit): add the `applicationjdbc` and `applicationjpa` negative fixtures to Answering and the `applicationjdbc` fixture to the ingester, with their rows in each `*ArchitectureRulesTest`. They reference the not-yet-written rule, so the red step is a compile failure of `compileTestJava` (D9).
- [x] 2.2 Add `applicationDoesNotUsePersistence(base)` to both `ArchitectureRules`, and run it on production classes in both `*ArchitectureTest`s. Verify `./gradlew :answering:answering-app:test :ingester:ingester-app:test` passes, with the negative tests reporting their fixtures.

## 3. The `event_inbox` table

- [x] 3.1 Test-first (integration-test): extend `AnsweringSchemaMigrationIT` with `shouldCreateEventInboxColumns`. It reads `information_schema.columns` and the primary key for `event_inbox` and compares them with the expected names and types from D6 (no `tenant_id`, no `generation_id`). Verify it fails.
- [x] 3.2 Add `V2__7_create_event_inbox.sql` (D6), and the package-private `EventInboxEntity` in `infrastructure/persistence` with native `uuid` id, `@JdbcTypeCode(SqlTypes.JSON)` payload and `@ToString(onlyExplicitlyIncluded = true)` on the id. Verify the schema test passes, `MigrationNamingTest` passes, and `ddl-auto: validate` accepts the entity (`AnsweringApplicationIT`).

## 4. Domain: record inbox event

- [x] 4.1 Add `InboxEvent` and `RecordInboxEventCommand` (records with `@Builder(toBuilder = true)`) in `domain/model`, the `InboxRepository` port in `domain/port`, and `SOME_*` fixtures for both records in Answering's `testFixtures` (D4). Verify it compiles and the domain ArchUnit rules pass.
- [x] 4.2 Test-first (unit): `RecordInboxEventHandlerTest`, with a fixed `Clock`. `shouldRecordEventStampedWithReceivedAt` checks that the port receives the expected `InboxEvent` (one built expected object). `shouldReportSkippedDuplicate` checks the handler's result when the port returns `false`. Verify both fail.
- [x] 4.3 Implement `RecordInboxEventHandler` with `@Transactional`, returning the port's boolean (D4). Verify the unit tests pass with `./gradlew :answering:answering-app:test`. Do not run the full-context ITs yet: the context has no `InboxRepository` bean until 5.2.

## 5. Persistence adapter

- [x] 5.1 Test-first (integration-test): `JpaInboxRepositoryAdapterIT`. It calls the port inside a `TransactionTemplate` (D5). Recording an `InboxEvent` gives one row that equals the expected `InboxRow`, compared recursively with the payload read back as JSON. Recording the same event id again returns `false` and leaves the row unchanged. Use fresh event ids per test. Verify both fail on the missing adapter bean, not on anything else.
- [x] 5.2 Implement the package-private `EventInboxJpaRepository`, with its native `@Modifying` `INSERT … ON CONFLICT (event_id) DO NOTHING`, and `JpaInboxRepositoryAdapter implements InboxRepository`, which serializes the payload with Boot's `JsonMapper` (D5), and declare the `Clock.systemUTC()` bean in `application/config`. Verify the adapter IT, `AnsweringApplicationIT` and the adapter-visibility ArchUnit rule pass.

## 6. Consumer and listener

- [x] 6.1 Add `TestContainerSupport.createTopics(...)` and call it in `FullContextIntegrationTest`'s static block for `SourceFetchFailed.TOPIC`, with 3 partitions and 1 replica (D7). Add a raw `KafkaProducer<String, byte[]>` helper to the test fixtures that sends a `WireRecord` exactly as given and returns its `RecordMetadata`. Verify `AnsweringKafkaContainerIT` and the existing integration tests still pass.
- [x] 6.2 Test-first (integration-test): `SourceFetchFailedInboxIT`.
  - `shouldRecordWireFormatRecordOnce` covers ticket AC1. It replays the fixture byte for byte and expects one row with partition and offset from `RecordMetadata`, as one expected object compared recursively.
  - `shouldSkipRedeliveredEventId` covers AC2: two deliveries plus a sentinel with the same key.
  - `shouldNotRecordTypeOutsideContract`, parameterized over an application class and `java.util.HashMap` as `__TypeId__`, each followed by a sentinel (D8, test 3).

  Verify all three fail.
- [x] 6.3 Implement the package-private consumer configuration in `application/config`: a `DefaultKafkaConsumerFactoryCustomizer` that sets the key and value deserializers, with a type resolver that accepts only `IngesterEvent`'s permitted subclasses (D2) and `SourceFetchFailedListener` in `application/stream` (D4), which builds the command and calls the handler, and nothing else. Verify the three ITs pass and `./gradlew :answering:answering-app:test` (ArchUnit, including the rule from group 2) passes.
- [x] 6.4 Integration-test (not test-first: 1.2 already set `earliest`): port `FreshDatabaseContext` into Answering's test fixtures, passing `--server.port=0` (D8). Add `shouldRecordEventProducedBeforeGroupFirstJoins` (D8, test 4): produce first, then start a fresh-database context with a fresh group id, and await the row in that database. Verify it passes, and that it fails with `auto-offset-reset: latest` as a temporary local check that is not committed.

## 7. Docs and final checks

- [x] 7.1 Update E1's "Done when" in `docs/plan/epics.md` to the tested chain in D10. Verify the text names the four checks.
- [x] 7.2 Run `./gradlew spotlessApply`, then `DOCKER_HOST=unix://$HOME/.orbstack/run/docker.sock ./gradlew build`. Verify `BUILD SUCCESSFUL`, and that the integration-test report includes the new tests by count (not just success), with the JaCoCo gate green.
- [ ] 7.3 Run the Compose smoke check locally (`docker compose up` from empty volumes, then every service healthy). Verify Answering reports healthy and its log shows the `answering` group assigned partitions of `source.fetch-failed`. If it stalls before the ingester creates the topic, raise it as in design D7 rather than adding `depends_on`.

## Workflow follow-up

- Open the pull request with `/create-pr` (`Closes #7`). CI must pass `build`, `compose-smoke` and `evaluationTest`.
- After review, archive with `/openspec-archive-change 7-answering-records-events-in-event-inbox` as the last commit on the branch.
