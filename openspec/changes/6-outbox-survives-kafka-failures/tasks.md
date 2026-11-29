# Tasks

## 1. Production configuration (design D1, D2, D3, D8)

- [ ] 1.1 unit: write `OutboxConfigurationTest` (main `application.yml`, then with `application-test.yml` layered on top) and watch it fail on the current defaults
- [ ] 1.2 Set the D1 retry and ordering values and the D3 `sca.outbox` values in the main `application.yml`, and the D2 producer timeouts under `spring.kafka.producer.properties`. Replace the stale "until #6" comment. Add the millisecond backoff to `application-test.yml`. Verify `OutboxConfigurationTest` passes
- [ ] 1.3 Add `OutboxDeliveryProperties` (package-private record, `@ConfigurationProperties("sca.outbox")`) and enable it. Verify the `IngesterApplicationIT` context starts

## 2. Producer-timeout rule (design D2)

- [ ] 2.1 unit: test that the producer-timeout check rejects a `delivery.timeout.ms` that is not below the send wait (read through `new ProducerConfig(props)`, so defaults and string values count) and accepts the production values. Implement it in the producer configuration so startup fails on a breach. Verify the test passes and `IngesterApplicationIT` still starts

## 3. Handler: configurable wait and stuck-record alert (design D3, D4)

- [ ] 3.1 unit: extend `KafkaOutboxHandlerTest`. A failure younger than `stuckAfter` rethrows with no count and no stuck-record log. A failure older than it, from the send or from before it (missing event id), rethrows, increments `sca.outbox.records.stuck{topic}` once and logs at `ERROR` with the record id, key, topic and failure count. The send waits the configured `sendTimeout`. Use a fixed `Clock` and a `SimpleMeterRegistry`. Watch the tests fail
- [ ] 3.2 Inject `OutboxDeliveryProperties`, `Clock` and `MeterRegistry` into `KafkaOutboxHandler`, and add a `Clock.systemUTC()` bean in a package-private messaging configuration. Verify the 3.1 tests and the existing publishing ITs pass

## 4. A Kafka broker that can be cut off (design D5, D6)

- [ ] 4.1 Add `testcontainers-toxiproxy` (Boot-managed) to the ingester's `testFixturesApi`, and the Toxiproxy image constant to `TestContainerSupport`. Confirm `ghcr.io/shopify/toxiproxy:2.13.0` publishes amd64 and arm64, and verify `compileTestFixturesJava` succeeds
- [ ] 4.2 integration-test: write `OutageKafkaIT`. A producer on the proxied address succeeds, fails after `cutOff()`, and succeeds again after `restore()` at the same address, while the shared `KAFKA` stays reachable throughout. Implement the `OutageKafka` fixture until it passes
- [ ] 4.3 Add `FreshDatabaseContext.startWithKafka(bootstrapServers, properties...)`, with `start(...)` delegating to it. Verify `FreshDatabaseContextIT` still passes

## 5. Outage behaviour (design D7)

- [ ] 5.1 integration-test: `OutboxKafkaOutageIT.shouldDeliverOnceWhenKafkaReturnsAfterMoreThanFiveFailures`, set up in the D7 order (context, reader, cut, publish). The failure count passes 5, Kafka is restored, exactly one record arrives, and neither the stuck counter nor a stuck-record log line appears. Red first: watch it fail with `namastack.outbox.retry.max-retries=3` passed to the context. Then remove the argument and verify it passes
- [ ] 5.2 integration-test: `OutboxKafkaOutageIT.shouldHoldLaterRecordWithSameKeyBehindFailingRecord` (D7 setup order, one recursive comparison): B stays at failure count 0 and `NEW` while A fails, then A arrives before B, once each. Verify it passes
- [ ] 5.3 integration-test: `OutboxStuckRecordIT.shouldRaiseMetricAndErrorLogWhenRecordFailsPastStuckTime` (D7 setup order, one recursive comparison): with `stuck-after=1s`, the counter rises above 0 and the captured `ERROR` line names the record id, key, topic and failure count. Verify it passes

## 6. Docs

- [ ] 6.1 Add a PRD §9 row for the Toxiproxy image (and the module, Boot-managed with toxiproxy-java 2.1.11). Verify the row renders in the table
- [ ] 6.2 In system design §3.1, add the producer-timeout rule (delivery timeout below the send wait, D2) and the stuck-record defaults and metric name (D4) to the drain-side bullet. Verify the wording still says "no retry limit" and "10 s"

## 7. Integration checks

- [ ] 7.1 Run `./gradlew spotlessApply`, then `./gradlew build` with `DOCKER_HOST` set to the OrbStack socket. Verify it is green, and that the integration-test count rose by the new ITs

## Workflow follow-up

- Open the PR with `/create-pr`, including the "Decided without the owner" section.
- After review, archive with `/openspec-archive-change 6-outbox-survives-kafka-failures` as the last commit.
