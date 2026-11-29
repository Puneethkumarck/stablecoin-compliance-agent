# Design

## Context

- **What #5 left in place:** the outbox from #5 keeps namastack 2.0.0's retry defaults: 3 retries, then exponential backoff from 2 s to 60 s. After that the record is marked `FAILED`. `KafkaOutboxHandler` sends with `kafkaTemplate.send(record).get(10, SECONDS)` and rethrows any failure.
- **Producer:** it uses Kafka's client defaults: `max.block.ms` 60 s, `request.timeout.ms` 30 s and `delivery.timeout.ms` 120 s.
- **What namastack 2.0.0 does, read from the source jars on 2026-11-29:**
  - **Giving up:** a record gives up when `failureCount > maxRetries` (`OutboxRecord.retriesExhausted`). Only then does `PermanentFailureOutboxRecordProcessor` mark it `FAILED`. The default retry policy retries every exception when no include or exclude list is set.
  - **Ordering:** `processing.stop-on-first-failure` (default `true`) stops a key's run at its first record that isn't completed. The key query rejects a record whenever an earlier incomplete record with the same key exists (`noEarlierIncompleteRecord`), whatever its status or retry time. A failing record therefore holds back its key's later records.
  - **Handler metadata:** `OutboxRecordMetadata` gives the handler `createdAt`, `failureCount` (failures before this attempt) and `recordId`.
  - **Backoff:** `ExponentialBackOffStrategy` computes `initialDelay × multiplier^(failureCount−1)`, capped at `maxDelay`.
- **Metrics:** `spring-boot-starter-actuator` already brings `spring-boot-micrometer-metrics` and `micrometer-core` 1.18.0, so a `MeterRegistry` bean exists. The management port exposes only `health`, and stays that way.
- **Test setup:** integration tests share one Kafka and one PostgreSQL container per JVM. They run sequentially, with no parallel forks and no JUnit parallelism. Outbox rows on the shared database can be drained by any cached context (#5 D12).

## Goals / Non-Goals

**Goals:**
- Production settings that never give up on a record and never reorder a key, each one set explicitly.
- A send that the handler reports as failed has been abandoned by the producer, so the producer adds no copy of its own. Delivery stays at least once (D2).
- A stuck-record signal that operations can alert on once metrics are exported.

**Non-Goals:**
- Exporting metrics, or exposing `/actuator/metrics` or Prometheus. That stays out until an epic needs it.
- Classifying errors: every handler failure is retried.

## Decisions

### D1. Production retry and ordering settings, all in the main `application.yml`

```yaml
namastack.outbox:
  retry:
    policy: exponential
    max-retries: 2147483647      # Integer.MAX_VALUE: failure_count is an INT and can never exceed it (#5 D2)
    exponential: { initial-delay: 1s, multiplier: 2.0, max-delay: 60s }
  processing:
    stop-on-first-failure: true  # namastack's default, pinned because per-key ordering depends on it
```

- **Initial delay:** 1 s, following the ArcPay reference (§6), instead of namastack's 2 s. The ticket fixes only the cap.
- **The test profile** sets `initial-delay: 10ms` and `max-delay: 100ms`, for the ticket's "millisecond backoff". It sets nothing else under `retry` or `processing`, so tests exercise the production limit and ordering.
- *Alternative:* a custom `OutboxRetryPolicy` bean. It gives the same behaviour in more code, and the properties are what the ticket's criterion inspects.

### D2. The producer abandons a send before the handler stops waiting

A timed-out `Future.get` doesn't cancel the send. With the client defaults, the producer keeps the record for up to 120 s and may deliver it after namastack has already retried, which gives two copies with the same `X-Event-Id`.

**The rule is that `delivery.timeout.ms` must be less than the handler's send wait.**
- `KafkaTemplate.send` calls `producer.send` synchronously, and the `max.block.ms` wait (metadata or buffer) happens inside that call, before `get(sendTimeout)` starts counting.
- A failure the handler sees has therefore been given up by the producer as well.
- `max.block.ms` is still lowered, so an attempt against a dead broker takes seconds rather than 60 s.

Production values go under `spring.kafka.producer.properties`:

| Setting | Value |
|---|---|
| `max.block.ms` | 3000 |
| `request.timeout.ms` | 4000 |
| `delivery.timeout.ms` | 5000 (Kafka requires at least `linger.ms` + `request.timeout.ms`) |
| send wait (`sca.outbox.send-timeout`) | 10 s, the value system design §3.1 states |

- **Startup check:** a package-private check in the producer configuration parses the producer properties with Kafka's own definition (`ProducerConfig.configDef().parse(...)`), so unset keys take Kafka's defaults and string values are parsed, without the config dump a `ProducerConfig` logs. It fails startup when `delivery.timeout.ms` is not below the send wait, so a later tuning edit can't silently bring the duplicate back. A unit test covers it.
- **The residual case:** when the delivery timeout passes, Kafka also expires batches that are still in flight. A request the broker has already written can therefore be reported as failed and then re-sent, which gives at-least-once delivery with the same `X-Event-Id`. Answering skips those by event id (system design §3.1, #7).
  - The rule removes only the copies the producer would add on its own.
  - A 4 s `request.timeout.ms` is below Kafka's advice for replicated clusters (above `replica.lag.time.max.ms`, 30 s). It suits the single Stage 1 broker; revisit it with the Stage 2 cluster.
  - In the outage test, the window is a restore that lands exactly on a batch's expiry. Each cut lasts many delivery timeouts, so the window is a few milliseconds a run.
- **Owner level?** No. The send stays synchronous with a 10 s wait, as §3.1 says. The rule is recorded in §3.1 as added detail.

### D3. Delivery settings as one properties record

`@ConfigurationProperties("sca.outbox")`, `record OutboxDeliveryProperties(Duration sendTimeout, Duration stuckAfter)`, package-private in `infrastructure/messaging`:
- `sendTimeout` defaults to 10 s (`@DefaultValue`).
- `stuckAfter` defaults to 5 minutes (`@DefaultValue`).
- Both values are set in the main `application.yml`, so the defaults can be seen there.

The handler takes them through its constructor in place of the `SEND_TIMEOUT_SECONDS` constant.

### D4. The stuck-record alert lives in the handler's failure path

When the handler fails for any reason, it works out `age = now − metadata.createdAt()` from an injected `Clock`.
- **When `age > stuckAfter`:**
  - It logs at `ERROR`: "Outbox record {recordId} with key {key} for topic {topic} has been failing for {age}, failure {failureCount + 1}".
  - It increments the counter `sca.outbox.records.stuck`, tagged `topic`.
- **Always:** it then rethrows as before.
- **Before `stuckAfter`,** a failure raises neither.

Decided here:
- **Where:** in the handler, not an `OutboxInstrumentation`. The handler already has the metadata, and the instrumentation interface sits in namastack-core with Kotlin function parameters. The handler is plain Java and unit-testable with a fixed `Clock` and a `SimpleMeterRegistry`. Its whole body is wrapped, so the check also covers a failure before the send, such as a missing event id in the context.
- **What "time spent failing" means:** it is measured from `createdAt`, because namastack keeps no first-failure timestamp. A record is first attempted within a polling interval of its commit, so the two differ by seconds. The one exception is a record held behind an earlier failing one. It isn't attempted at all while held, so it raises nothing until it is first in line. If it then fails, its age includes the wait. That is fine, because the event is that late.
- **Counter, not gauge:** each stuck attempt counts once. With the 60 s cap, a stuck record adds about one a minute, so "rate above zero" is the alert. A gauge of currently stuck records would need state shared across instances, and an outbox-table query, for no gain at Stage 1.
- **Default of 5 minutes:** that is about ten failed attempts: a 1 s backoff doubling and about 5 s per failed send, with the last three or four at the 60 s cap. Short Kafka restarts (well under a minute) don't alert, and a real outage alerts within minutes. It is a placeholder until operations has real numbers.
- **The `Clock`:** a `Clock.systemUTC()` bean in `application/config`, the ingester's one clock, since none existed yet. Later components inject the same bean.

### D5. Making Kafka unreachable: Toxiproxy in front of a dedicated broker

The `OutageKafka` fixture in the ingester's `testFixtures` is started lazily, once per JVM, and only by the outage tests:
- **Start order:** Toxiproxy must run before Kafka starts. Testcontainers resolves the advertised-listener supplier while the Kafka container is starting, and the supplier reads Toxiproxy's mapped port.
  1. A Docker `Network`.
  2. A `ToxiproxyContainer` (`ghcr.io/shopify/toxiproxy:2.13.0`) on it, started.
  3. The proxy from `0.0.0.0:8666` to `kafka:19092`, created. A proxy can exist before its upstream does.
  4. A `KafkaContainer` on the network, with the same image and auto-creation setting as `TestContainerSupport` and the network alias `kafka`, started.
- **Listener:** the broker gets an extra listener, `withListener("kafka:19092", () -> toxiproxyHost + ":" + mappedProxyPort)`. Clients that bootstrap through the proxy are told to keep using the proxy's address.
- **Operations:** `cutOff()` disables the proxy, which closes open connections and refuses new ones. `restore()` enables it again.
- **Two addresses:**
  - `proxiedBootstrapServers()` is what the application uses.
  - `directBootstrapServers()` is the broker's own address, used by `KafkaTopicReader` so the assertions never pass through the cut.
- **Dependency:** `org.testcontainers:testcontainers-toxiproxy` is managed by Boot's Testcontainers 2.0.5 BOM and brings `eu.rekawek.toxiproxy:toxiproxy-java` 2.1.11. The image tag is pinned in `TestContainerSupport` and recorded in PRD §9. It isn't in `compose.yaml`, so `ComposeImagesTest` is unaffected.
- **Why a dedicated broker:** cutting the shared broker off would break every other cached context that polls it.

**Alternatives:**
- **`docker pause` on the broker:** rejected. It needs no dependency, but a paused broker's kernel still accepts and buffers produce requests. On unpause the broker applies every buffered attempt, which gives duplicates and a flaky exactly-once assertion.
- **Stopping and restarting the container:** rejected. The mapped port changes, which the ticket rules out.

### D6. `FreshDatabaseContext` takes a broker address

Repeating `--spring.kafka.bootstrap-servers` on the command line joins the values with commas rather than overriding the first. A new `FreshDatabaseContext.startWithKafka(String bootstrapServers, String... properties)` therefore takes the address, and `start(String...)` delegates to it with the shared broker.

### D7. The outage tests

Each one runs its own `FreshDatabaseContext` on the outage broker, with these test-only producer settings:

```
spring.kafka.producer.properties.max.block.ms=1000
spring.kafka.producer.properties.request.timeout.ms=1000
spring.kafka.producer.properties.delivery.timeout.ms=1500
sca.outbox.send-timeout=3s
```

- **Order of setup, every test:** start the fresh context while Kafka is reachable, so its `KafkaAdmin` creates `source.fetch-failed` on the dedicated broker (auto-creation is off). Then open `KafkaTopicReader.fromEnd(directBootstrapServers(), topic)`, which needs the topic to exist. Only then call `cutOff()` and publish.
- **Outage, delivered once** (with `stuck-after=1h`):
  1. Cut off, publish in a transaction, then poll the fresh database's `ingester_outbox_record.failure_count` until it is above 5.
  2. Restore, then await one record on the direct address.
  3. Wait the `BOUNDED_WAIT` for any further record with that key.
  4. Assert one expected projection with a single recursive comparison: the record count for the key (1), the stuck counter (0), and whether a stuck-record line appears in the captured output (false). This also covers "recovers in time raises nothing".
  - **Red step:** run it first with `namastack.outbox.retry.max-retries=3` as a context argument. The record goes `FAILED` at failure count 4 and never passes 5, so the test must fail. This shows the test can tell no limit from the default.
- **Ordering:**
  1. Cut off, publish A then B with the same Official source and different reasons.
  2. Poll until A's failure count is at least 3, then snapshot B's row status and failure count. While both are failing, topic order alone proves nothing; this snapshot is what tells them apart.
  3. Restore, then await two records.
  4. Assert one projection: B's snapshot (`NEW`, 0), then the ordered reasons of the received values (A, B).
- **Stuck** (with `stuck-after=1s`):
  1. Cut off, publish, then poll the context's `MeterRegistry` until `sca.outbox.records.stuck{topic=source.fetch-failed}` is above 0.
  2. Find the `ERROR` line in output captured with Boot's `OutputCaptureExtension`. Assert one projection: whether the counter is above 0, then whether that line names the record id read from the row, the key, the topic and a failure count.
  3. Restore.
- **Clean-up:** every test restores in `finally`, so a failure never leaves the broker cut off for the next test.

### D8. The production-configuration criterion is a unit test

`OutboxConfigurationTest` in `src/test` loads the main `application.yml` with `YamlPropertySourceLoader`. It reads the namastack, `sca.outbox` and `spring.kafka.producer.properties` keys with a `Binder`, then asserts the D1, D2 and D3 values with one recursive comparison. Each key is read as the string written in the file, not bound to its settings class, because namastack's defaults equal several production values and would hide a missing key. A second case layers `application-test.yml` on top and asserts that the limit and ordering are unchanged and that the delays are under a second. This reads the files themselves, with no profile resolution involved.

## Decided without the owner

The ticket left these open. Each was decided here, under `/ticket-loop`, with its reason in the decision named:

- An initial backoff of 1 s, following ArcPay, rather than namastack's 2 s (D1).
- Producer timeouts of `max.block.ms` 3 s, `request.timeout.ms` 4 s and `delivery.timeout.ms` 5 s, plus a startup check that the delivery timeout is below the 10 s send wait (D2).
- Two new settings, `sca.outbox.send-timeout` (10 s) and `sca.outbox.stuck-after` (5 minutes) (D3, D4).
- "Time spent failing" is measured from the record's `createdAt` (D4).
- The alert is a counter, `sca.outbox.records.stuck{topic}`, incremented on each stuck attempt, rather than a gauge (D4).
- The outage tests use Toxiproxy in front of a dedicated broker, rather than `docker pause` (D5).

## Risks / Trade-offs

- **[The test-profile delays apply to every test]** → They only make retries fast. No test relies on a slow retry.
- **[The outage tests take tens of seconds]** → Every wait is a poll on an observed condition, never a fixed sleep. Five failures at about 1.5 s each plus a millisecond backoff take about 10 s.
- **[Toxiproxy's extra listener depends on how `KafkaContainer` handles `withListener`]** → The first task is a fixture test that proves cut-off and restore. If the listener approach fails, the fallback is to run the broker with a fixed host port behind the proxy, recorded here before switching.
- **[A counter alert needs an exporter to be useful]** → That is out of scope, as the ticket says. The error log works today.

## Migration Plan

This is configuration only, with no schema change. Records already pending in a local database under the old limit of 3 pick up the new policy at the next attempt, because namastack evaluates `maxRetries` when it retries. A row that was already marked `FAILED` stays failed. No deployed environment has any.
