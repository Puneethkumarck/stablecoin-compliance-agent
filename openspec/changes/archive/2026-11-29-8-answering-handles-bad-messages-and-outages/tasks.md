# Tasks

## 1. Poison detection before the domain

- [x] 1.1 Test-first (unit), for design D1:
  - **`EventIdHeader`:** a valid UUID header gives the UUID. A missing header throws `SerializationException`, and so does a non-UUID one.
  - **The checking value deserializer:** with a valid header it delegates. With a missing or non-UUID header it throws `SerializationException` without calling the delegate.
  - **`SourceFetchFailedListener`:** a record with a null value throws `DeserializationException` and never calls the handler.

  Verify the tests fail.
- [x] 1.2 Implement the public final `EventIdHeader` in `application/stream`, and the check, which wraps the JSON delegate inside the value `ErrorHandlingDeserializer` in `KafkaConsumerConfiguration`. Give `SourceFetchFailedListener` its null-value guard, and make it read the id through `EventIdHeader`. Its `IllegalArgumentException` path goes. Verify that the unit tests and `SourceFetchFailedInboxIT` pass.

## 2. The dead-letter sender and its topic

- [x] 2.1 Test-first (unit): `DeadLetterKafkaTemplateTest` on Spring Kafka's `MockProducerFactory`/`MockProducer` (design D5). It has three tests:
  - `shouldRefuseTopicWithoutDltSuffix`: sending to `source.fetch-failed` throws `IllegalArgumentException`, and the mock producer has no history.
  - `shouldRefuseRawProducerAccess`: `execute` and `executeInTransaction` throw `UnsupportedOperationException`.
  - `shouldSendToDltTopic`: a send to `source.fetch-failed.dlt` appears in the mock producer's history.

  Verify all three fail.
- [x] 2.2 Implement the package-private `DeadLetterKafkaTemplate` in `application/config`. It overrides `doSend(ProducerRecord, Observation)`, `execute` and `executeInTransaction`. Add a `DefaultKafkaProducerFactoryCustomizer` that sets `StringSerializer` and `ByteArraySerializer` on Boot's producer factory, without using `buildProducerProperties()`. Add the template bean, and the `source.fetch-failed.dlt` `NewTopic` bean with 1 partition and 1 replica. In `application.yml`, set `spring.kafka.producer.properties` `max.block.ms: 3000`, `request.timeout.ms: 4000` and `delivery.timeout.ms: 5000`, with a comment that ties them to the recovery pace and `max.poll.interval.ms`. Verify the unit tests pass.
- [x] 2.3 Integration-test, against the cached context:
  - the context's only `KafkaTemplate` bean refuses a send to `source.fetch-failed`
  - `source.fetch-failed.dlt` exists on the test broker after startup, without `FullContextIntegrationTest` creating it

  Verify both pass. As a temporary local check that is not committed, verify that the topic check fails when the `NewTopic` bean is removed.

## 3. Error handler: dead-letter poison, retry everything else

- [x] 3.1 Test-first (unit): `ConsumerErrorHandlingTest` builds the error handler and recoverer exactly as production does (design D2–D4), with test intervals, a `SimpleMeterRegistry` and a mocked `KafkaAdmin`. Cover four cases:
  - a record whose `DeserializationException` is wrapped in `ListenerExecutionFailedException` is recovered on the first failure, and `sca.inbox.records.dead-lettered{topic=source.fetch-failed}` rises by one
  - a record failing with `CannotCreateTransactionException`, or with `ClassCastException`, is not recovered: the consumer is sought back to it, and `sca.inbox.records.retried{topic=source.fetch-failed}` rises
  - when the dead-letter send fails, the consumer is sought back to the poison record, the dead-letter counter is unchanged, and `KafkaAdmin.initialize()` was called
  - the error handler has no `maxRecoveryFailures` limit

  Verify the tests fail.
- [x] 3.2 Implement the `DefaultErrorHandler` bean, with these parts:
  - classifications replaced so that only `DeserializationException` is non-retryable
  - an `ExponentialBackOff` from the `sca.inbox.retry` properties record, with `maxAttempts` and `maxElapsedTime` set to `Long.MAX_VALUE` explicitly
  - the `RetryListener` that logs at `WARN` and increments the retry counter
  - the counting `ConsumerAwareRecordRecoverer` around a `DeadLetterPublishingRecoverer` with destination `topic + ".dlt"` and partition `-1`, which calls `KafkaAdmin.initialize()` when a send fails and then rethrows

  In `application.yml`, set `sca.inbox.retry.initial-interval: 1s`, `multiplier: 2` and `max-interval: 60s`, with a comment that ties the cap to the outbox and to `max.poll.interval.ms`. Verify the unit tests pass.
- [x] 3.3 Unit: a config-file test that reads the three `sca.inbox.retry` keys and the three producer timeouts from `application.yml` as raw strings, and compares them with the production values (learning.md). Verify it passes, and that it fails when a key is deleted.

## 4. Integration: poison records

- [x] 4.1 Add test-fixtures helpers:
  - **a dead-letter reader:** it reads `source.fetch-failed.dlt` from the earliest offset up to a snapshot of the end offsets. It returns the records with a given key and `kafka_dlt-original-consumer-group`, as key, value bytes and `X-Event-Id`.
  - **a drain wait:** it uses `AdminClient` to wait until a group's committed offsets equal the end offsets on every partition of `source.fetch-failed`.
  - **producer helpers** that send undeserializable value bytes, a null value, the wire-format fixture without `X-Event-Id`, and the wire-format fixture with a non-UUID `X-Event-Id` (design D7).
- [x] 4.2 Integration-test, test-first: `DeadLetterIT`, parameterized over the four poison kinds. It runs in a `FreshDatabaseContext` with its own group id, and follows the steps in design D7:
  - drain the group
  - read the counter, taking 0 when it isn't registered
  - send the poison record and a same-key sentinel, wait for the sentinel's row, and drain again
  - expect one dead-letter copy for the poison record, as one expected object compared recursively
  - expect no inbox row for the poison record, and the counter up by exactly one

  This covers ticket AC1 and AC2. Verify it fails before 3.2 is in place, then passes.

## 5. Integration: a database outage

- [x] 5.1 Add `testcontainers-toxiproxy` to Answering's `testFixturesApi` and `TOXIPROXY_IMAGE` to its `TestContainerSupport`. Add the `OutagePostgres` fixture: pgvector behind Toxiproxy on its own network, started once per JVM, with `cutOff()`, `restore()`, and both a direct and a proxied JDBC URL. Add a `FreshDatabaseContext` start method that creates the database through the direct address and points the app at the proxied one (design D7). Verify that a context starts on it and closes cleanly.
- [x] 5.2 Integration-test: `DatabaseOutageIT`, which covers ticket AC3. Run it with test retry intervals and a short Hikari connection timeout, and follow the steps in design D7:
  - wait for a sentinel
  - cut the proxy and send a valid record with a unique key
  - while cut, wait until the retry counter has risen by at least 3, and check through the direct address that no row exists
  - restore in a `finally`
  - expect exactly one row through the direct address
  - then expect no dead-letter copy from this group

  Verify it passes. As a temporary local check that is not committed, verify that it fails when the backoff is given a small attempt limit.
  - Apply note: that check can't fail here (design D7), so the limit is covered by `ConsumerErrorHandlingTest.shouldNeverRecoverRetriedRecordHoweverOftenItFails`, which was checked to fail with `setMaxAttempts(2)`.

## 6. Local stack and docs

- [x] 6.1 Extend `scripts/compose-smoke.sh` to check that `source.fetch-failed.dlt` exists with 1 partition, the same way it checks `source.fetch-failed`. Verify `docker compose up` followed by the smoke script passes locally.
- [x] 6.2 Update these docs (design D6):
  - system design §18
  - system design §3.1, consumer bullet
  - system design §3.4
  - `engineering-decisions.md`, the outbox and observability rows
  - `backend-patterns-template.md` §10

  Verify that no remaining text says "may only consume" or "bounded retries" for Answering (`grep`).
- [x] 6.3 Read the C4 artifact (https://claude.ai/artifact/EWVZRBkTtqdFEqPCcgxmgL). If it shows Answering as only consuming from Kafka, add the `*.dlt` write and republish to the same link. Verify by reading the published version.

## 7. Finish

- [x] 7.1 Run `./gradlew spotlessApply`, then `./gradlew build`. Use `DOCKER_HOST=unix://$HOME/.orbstack/run/docker.sock` if Testcontainers can't find Docker. Verify `BUILD SUCCESSFUL`, and check that the new tests appear in the test reports with non-zero counts.
- [x] 7.2 Add lessons from this change to `docs/agents/learning.md`, following the rules at the top of that file. At least: kafka-clients skips the value deserializer for a null value, and a sentinel drains only its own partition.

## Workflow follow-up

- Open the pull request with `/create-pr` (`Closes #8`). CI must pass `build`, `compose-smoke` and `evaluationTest`.
- Have a fresh agent review the code and fix its findings (ticket-loop step 5).
- Archive the change with `/openspec-archive-change 8-answering-handles-bad-messages-and-outages` as the last commit on the branch.
