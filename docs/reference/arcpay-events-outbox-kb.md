# 07-EVENTS-OUTBOX Knowledge Base v1.0

**Project:** ArcPay - policy-controlled USDC payments for autonomous AI agents on Circle Arc L1
**Repository:** arcpay
**Scope:** The event backbone shared by all five ArcPay services: the namastack transactional outbox (MANDATORY-propagation publishers, three-table schema, instance registry), how the outbox poller drains records onto Kafka, the full cross-service event catalog with every TOPIC constant and its producer/consumer, topic naming, consumer-group strategy, JSON serialization, the Spring Boot 4 / Spring Cloud Stream auto-config exclusions, and end-to-end flows for agent provisioning and payment execution.
**Last Updated:** 2026-06-06
**Status:** Active development

---

## 1. Overview and the Problem It Solves

```
+============================================================================+
|                     THE PROBLEM IT SOLVES                                  |
+============================================================================+
|  ArcPay is five independent services (identity, policy-engine, compliance, |
|  payment-execution, settlement). They coordinate a payment without sharing |
|  a database. Every step is the same shape: change durable state in         |
|  Postgres AND tell other services about it over Kafka.                     |
|                                                                            |
|  Doing both as two separate writes is the DUAL-WRITE problem:              |
|    - DB commits, then the Kafka publish crashes  -> lost event, the saga   |
|      stalls forever (a payment stuck in PENDING).                          |
|    - Kafka publish succeeds, then the DB rolls back -> a phantom event for |
|      state that never existed (a screening for a payment that vanished).   |
|                                                                            |
|  ArcPay closes this gap with the TRANSACTIONAL OUTBOX. The event is        |
|  written to an outbox table inside the SAME database transaction as the    |
|  business change. A background poller later reads the table and publishes  |
|  to Kafka. Either both the row and the outbox record commit, or neither    |
|  does. Delivery is at-least-once; consumers must be idempotent.            |
|                                                                            |
|  The implementation is the namastack outbox starter plus two tiny shared   |
|  base classes in platform-infra. Every service inherits the same machine.  |
+============================================================================+
```

The event layer is the connective tissue between services. A service never calls another service's database, and (with one exception, the synchronous policy Feign call) rarely calls another service's REST API on the hot path. Instead it emits a domain event through a port, the outbox guarantees it lands on Kafka, and the interested service consumes it.

```
   DOMAIN (writes state + emits event)        INFRASTRUCTURE (drains to Kafka)
+------------------------------+        +-------------------------------------+
|  Command/Provisioning/Status |        |  Namastack poller (every 2s)        |
|  handler  @Transactional     |        |    reads {prefix}_outbox_record      |
|     |                        |        |    WHERE status='PENDING'           |
|     | eventPublisher         |        |         |                           |
|     v  .publish(event)       |        |         v                           |
|  EventPublisher (port)       |        |  AbstractOutboxHandler @OutboxHandler|
+------------------------------+        |    kafkaTemplate.send(TOPIC,key,evt)|
     |                                  +-------------------------------------+
     v   (same TX as the state write)              |
+------------------------------+                   v
| AbstractOutboxEventPublisher |            +-------------+
|  @Transactional(MANDATORY)   | --insert-> |   Kafka     | --> downstream
|  outbox.schedule(evt,key,ctx)|            |   topic     |     @KafkaListener
+------------------------------+            +-------------+
```

### Where the code lives

| Concern | Path |
|---------|------|
| Shared publisher base | `platform-infra/src/main/java/com/arcpay/platform/infrastructure/messaging/AbstractOutboxEventPublisher.java` |
| Shared handler base | `platform-infra/src/main/java/com/arcpay/platform/infrastructure/messaging/AbstractOutboxHandler.java` |
| Outbox header constants | `platform-infra/src/main/java/com/arcpay/platform/infrastructure/messaging/OutboxHeaders.java` |
| Per-service publisher port | `{service}/.../domain/port/EventPublisher.java` |
| Per-service publisher adapter | `{service}/.../infrastructure/messaging/*OutboxEventPublisher.java` |
| Per-service handler adapter | `{service}/.../infrastructure/messaging/*OutboxHandler.java` |
| Kafka consumers | `{service}/.../application/stream/*.java` |
| Outbox tables | `{service}/.../resources/db/migration/V*__*create_outbox_tables.sql` |
| Standards doc (intent) | `docs/standards/namastack-outbox.md` |

### Versions

| Component | Version | Source |
|-----------|---------|--------|
| Spring Boot | 4.0.6 | `gradle.properties` (`springBootVersion`) |
| Spring Cloud | 2025.1.1 | `gradle.properties` (`springCloudVersion`) |
| Namastack outbox starter | 1.6.0 | `gradle.properties` (`namastackVersion`) |
| Kafka broker (local) | apache/kafka 3.8.1 (KRaft) | `docker-compose.yml` |

> Note: `docs/standards/namastack-outbox.md` documents namastack `1.1.0` and a simpler `outbox.schedule(event, key)` call. The code is on `1.6.0` and uses the three-argument `outbox.schedule(event, key, context)` form to carry an `eventId`. Where this KB and the standards doc differ, the code is authoritative.

---

## 2. The Transactional Outbox — Why MANDATORY Propagation

The single most important rule in this layer is that the publisher MUST run inside the caller's transaction. It is enforced by `@Transactional(propagation = Propagation.MANDATORY)` on `AbstractOutboxEventPublisher.publish`.

```java
@Transactional(propagation = Propagation.MANDATORY)
public void publish(Object event) {
    Objects.requireNonNull(event, "event must not be null");
    var key = resolveKey(event);
    var eventId = UUID.randomUUID().toString();
    outbox.schedule(event, key, Map.of(OutboxHeaders.EVENT_ID_CONTEXT_KEY, eventId));
    log.debug("Scheduled outbox event type={} key={} eventId={}",
            event.getClass().getSimpleName(), key, eventId);
}
```

`MANDATORY` means: "there must already be a transaction; if there isn't, throw." Spring throws `IllegalTransactionStateException` if `publish` is ever called outside a transaction. This is deliberate — it makes the dual-write bug structurally impossible. The outbox INSERT and the business UPDATE share one commit boundary.

### WITHOUT vs WITH MANDATORY propagation

```
+-------------------------------------+   +-------------------------------------+
| WITHOUT outbox (naive dual write)   |   | WITH @Transactional(MANDATORY)      |
+-------------------------------------+   +-------------------------------------+
| @Transactional                      |   | @Transactional        (caller TX)   |
|   repo.save(agent)   -- commits     |   |   repo.save(agent)                  |
|   kafka.send(event)  -- may FAIL    |   |   publisher.publish(event)          |
|                                     |   |     -> outbox.schedule() INSERT     |
| crash here = state saved, no event  |   |   <both rows commit atomically>     |
| the provisioning saga never starts  |   |                                     |
|                                     |   | poller later reads outbox -> Kafka  |
| OR: send first, save rolls back     |   | if caller TX rolls back, the outbox |
| = phantom event, no backing state   |   |   row is never written. No phantom. |
+-------------------------------------+   +-------------------------------------+
```

The caller — always a domain or application service annotated `@Transactional` — owns the transaction. Examples of callers in the repo:

| Caller (the transaction owner) | Service |
|--------------------------------|---------|
| `OwnerCommandHandler.registerOwner` | identity |
| `AgentCommandHandler.registerAgent` | identity |
| `AgentProvisioningService.completeWalletCreation` | identity |
| `PaymentCreationService.create` | payment-execution |
| `PaymentStatusService.moveTo/reject/fail/complete` | payment-execution |
| `CompliancePortAdapter.publishScreeningRequest` | payment-execution |
| `ScreeningRequestHandler.handle` | compliance |
| `PolicyCommandHandler` (policy create) | policy-engine |
| `PolicyEvaluationService` (violation) | policy-engine |
| `TransferNotificationHandler.handle` | settlement |

### Key resolution (partition key)

The publisher resolves the Kafka partition key reflectively. The constructor of each per-service publisher passes an ordered list of accessor names; `resolveKey` tries each in turn and uses the first non-null value:

```java
private String resolveKey(Object event) {
    for (String fieldName : keyFieldNames) {
        try {
            var method = event.getClass().getMethod(fieldName);
            var value = method.invoke(event);
            if (value != null) {
                return String.valueOf(value);
            }
        } catch (NoSuchMethodException ignored) {
        } catch (Exception e) {
            throw new IllegalArgumentException(
                    "Error invoking accessor '" + fieldName + "' on " + event.getClass().getName(), e);
        }
    }
    throw new IllegalArgumentException("Event class has no non-null value for any of " + keyFieldNames + ": "
            + event.getClass().getName());
}
```

Choosing the key by business entity guarantees that all events for the same entity land on the same partition, preserving per-entity ordering. The per-service key lists are:

| Service | Publisher | Key field fallback chain |
|---------|-----------|--------------------------|
| identity | `OutboxEventPublisher` | `List.of("agentId", "ownerId")` |
| policy-engine | `OutboxEventPublisher` | `List.of("agentId")` |
| compliance | `ComplianceOutboxEventPublisher` | `List.of("paymentId")` |
| payment-execution | `PaymentOutboxEventPublisher` | `List.of("paymentId")` |
| settlement | `SettlementOutboxEventPublisher` | `List.of("paymentId")` |

Identity uses `agentId` first and falls back to `ownerId` because `OwnerRegistered` has no `agentId()` accessor — owner-only events partition by owner, agent events partition by agent.

---

## 3. The Two Shared Base Classes

Per-service messaging code is trivial because all behavior lives in two abstract classes in `platform-infra`. A concrete publisher and handler are typically under ten lines each.

### 3.1 AbstractOutboxEventPublisher (the write side)

Covered in Section 2. It takes an `Outbox` and a `List<String>` of key field names, schedules the event with a freshly minted `eventId` in the outbox context, and relies on `MANDATORY` propagation.

### 3.2 AbstractOutboxHandler (the drain side)

The handler is invoked by the namastack poller via the `@OutboxHandler` annotation. It resolves the topic from the event's static `TOPIC` field and the key + eventId from the record metadata, then sends to Kafka synchronously:

```java
@io.namastack.outbox.annotation.OutboxHandler
public void handle(Object event, OutboxRecordMetadata metadata) {
    var topic = resolveStaticField(event, "TOPIC");
    var key = metadata.getKey();
    var eventId = metadata.getContext().get(OutboxHeaders.EVENT_ID_CONTEXT_KEY);
    try {
        kafkaTemplate.send(buildRecord(topic, key, event, eventId)).get(10, TimeUnit.SECONDS);
        ...
    } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new RuntimeException("Kafka send interrupted for event " + event.getClass().getSimpleName(), e);
    } catch (Exception e) {
        log.error("Failed to publish event type={} topic={}: {}", ...);
        throw new RuntimeException("Kafka send failed for event " + event.getClass().getSimpleName(), e);
    }
}
```

Three decisions baked into this method:

- **Topic by reflection.** `resolveStaticField(event, "TOPIC")` reads the `public static final String TOPIC` from the event record. If the field is missing or not a `String`, it throws `IllegalArgumentException` — every event MUST carry a `TOPIC`. This is why the event catalog (Section 5) is exhaustive: the topic is part of the class.
- **Synchronous send with a 10s timeout.** `kafkaTemplate.send(...).get(10, SECONDS)` blocks. If Kafka is down the `get` throws, the handler rethrows, and namastack leaves the record `PENDING` to retry with exponential backoff. No event is silently dropped.
- **eventId travels as a Kafka header.** `buildRecord` attaches the `eventId` from the outbox context as the `X-Event-Id` header on the `ProducerRecord`, giving consumers a stable dedupe key:

```java
private ProducerRecord<String, Object> buildRecord(String topic, String key, Object event, String eventId) {
    var record = new ProducerRecord<String, Object>(topic, null, key, event);
    if (eventId != null) {
        record.headers().add(new RecordHeader(OutboxHeaders.EVENT_ID_HEADER, eventId.getBytes(StandardCharsets.UTF_8)));
    }
    return record;
}
```

`OutboxHeaders` defines the two constants the publisher and handler share:

```java
public static final String EVENT_ID_HEADER = "X-Event-Id";       // Kafka record header
public static final String EVENT_ID_CONTEXT_KEY = "eventId";     // namastack outbox context key
```

### 3.3 Per-service wiring (the whole thing)

The concrete classes are pure plumbing. Identity's publisher and handler in full:

```java
@Component
class OutboxEventPublisher extends AbstractOutboxEventPublisher implements EventPublisher {
    public OutboxEventPublisher(Outbox outbox) {
        super(outbox, List.of("agentId", "ownerId"));
    }
}

@Component
class AgentIdentityOutboxHandler extends AbstractOutboxHandler {
    public AgentIdentityOutboxHandler(KafkaTemplate<String, Object> kafkaTemplate) {
        super(kafkaTemplate);
    }
}
```

Per the architecture rules, these adapters are **package-private** classes that implement the domain port. The domain only ever sees the `EventPublisher` interface.

### 3.4 The domain port

Every service defines the same minimal port in its domain layer:

```java
public interface EventPublisher {
    void publish(Object event);
}
```

It is intentionally generic (`Object`) — the domain calls `eventPublisher.publish(new AgentActivated(...))` and knows nothing about Kafka, namastack, topics, or serialization. All five services declare an identical interface in their own `domain/port` package; there is no shared cross-service `EventPublisher` type.

---

## 4. The Outbox Table Schema and Lifecycle

Each service owns three outbox tables under a unique prefix, created by a Flyway migration. The prefix isolates services (and prevents collisions if they ever share a database) and MUST match `namastack.outbox.jdbc.table-prefix` in `application.yml` exactly, including the trailing underscore.

### 4.1 Prefixes and migrations

| Service | Table prefix | Migration file |
|---------|--------------|----------------|
| identity | `agentidentity_` | `identity/identity/src/main/resources/db/migration/V4__create_outbox_tables.sql` |
| policy-engine | `policyengine_` | `policy-engine/policy-engine/src/main/resources/db/migration/V5__42_create_outbox_tables.sql` |
| compliance | `compliance_` | `compliance/compliance/src/main/resources/db/migration/V8__113_create_outbox_tables.sql` |
| payment-execution | `paymentexecution_` | `payment-execution/payment-execution/src/main/resources/db/migration/V2__142_create_outbox_tables.sql` |
| settlement | `settlement_` | `settlement/settlement/src/main/resources/db/migration/V2__151_create_outbox_tables.sql` |

### 4.2 The three tables

```
+-----------------------------+   +--------------------------+   +-------------------------+
|  {prefix}_outbox_record     |   | {prefix}_outbox_instance |   | {prefix}_outbox_partition|
+-----------------------------+   +--------------------------+   +-------------------------+
|  id            (PK)         |   | instance_id   (PK)       |   | partition_number  (PK)  |
|  status        PENDING/...  |   | hostname                 |   | instance_id             |
|  record_key                 |   | port                     |   | version  (optimistic)   |
|  record_type                |   | status   ACTIVE          |   | updated_at              |
|  payload       (TEXT, JSON) |   | started_at               |   +-------------------------+
|  context       (TEXT)       |   | last_heartbeat           |       maps a partition to the
|  created_at / completed_at  |   | created_at / updated_at  |       instance that owns it
|  next_retry_at              |   +--------------------------+
|  failure_count / reason     |     tracks live app instances
|  partition_no               |     for heartbeat failover
|  handler_id                 |
+-----------------------------+
```

| Table | Purpose |
|-------|---------|
| `{prefix}_outbox_record` | One row per scheduled event: serialized `payload`, `record_key` (partition key), `context` (carries `eventId`), `status`, retry metadata (`next_retry_at`, `failure_count`, `failure_reason`), and `partition_no`. |
| `{prefix}_outbox_instance` | One row per running application instance, with `last_heartbeat`. Lets namastack detect a dead instance and reassign its partitions. |
| `{prefix}_outbox_partition` | Maps each partition number to the instance currently processing it, guarded by an optimistic-lock `version` column for safe reassignment. |

Three indexes on the record table back the poller query and the per-key lookup:

```sql
CREATE INDEX idx_agentidentity_outbox_record_status    ON agentidentity_outbox_record (status, next_retry_at);
CREATE INDEX idx_agentidentity_outbox_record_key       ON agentidentity_outbox_record (record_key, created_at);
CREATE INDEX idx_agentidentity_outbox_record_partition ON agentidentity_outbox_record (status, partition_no, next_retry_at);
```

### 4.3 Record lifecycle

```
   publish() INSERT
        |
        v
   status = PENDING  ---(poller picks up, send OK)---> status = COMPLETED, completed_at set
        |                                                   |
        | (Kafka send throws)                               | (processing.delete-completed-records
        v                                                   |  true in prod -> row removed;
   failure_count++, failure_reason set,                     v  false in tests -> row kept)
   next_retry_at = now + backoff                       row drained from the table
        |
        | (poller retries when now >= next_retry_at, exponential)
        +---------------------------------> back to send attempt
```

Retry is configured per service in the `namastack.outbox` block (Section 6): exponential, max 5 retries, 1s initial delay doubling to a 60s cap.

---

## 5. The Event Catalog (all five services)

Every event is a Java record with a `public static final String TOPIC`. Cross-service events live in a `-api` module so consumers can deserialize them onto the exact same FQCN (Section 7). The table below is the complete catalog grounded in the source.

### 5.1 Topics, producers, consumers

| Topic (`TOPIC` constant) | Event record | Producer (call site) | Consumer (`@KafkaListener`) |
|--------------------------|--------------|----------------------|------------------------------|
| `owner.registered` | `OwnerRegistered` | identity `OwnerCommandHandler.registerOwner` | none in repo (broadcast/audit) |
| `agent.registration-requested` | `AgentRegistrationRequested` | identity `AgentCommandHandler.registerAgent` | identity `AgentProvisioningTrigger` (starts Temporal saga) |
| `agent.wallet-provisioned` | `AgentWalletProvisioned` | identity `AgentProvisioningService.completeWalletCreation` | none in repo |
| `agent.on-chain-registered` | `AgentOnChainRegistered` | identity `AgentProvisioningService.completeOnChainRegistration` | none in repo |
| `agent.activated` | `AgentActivated` | identity `AgentProvisioningService.completeOnChainRegistration` | none in repo |
| `agent.deactivated` | `AgentDeactivated` | identity `AgentCommandHandler.deactivate` | none in repo |
| `agent.reactivated` | `AgentReactivated` | identity `AgentCommandHandler.reactivate` | none in repo |
| `agent.metadata-updated` | `AgentMetadataUpdated` | identity `AgentCommandHandler.updateMetadata` | none in repo |
| `agent.policy-updated` | `AgentPolicyUpdated` | identity `AgentCommandHandler` (policy update) | none in repo |
| `agent.provisioning-failed` | `AgentProvisioningFailed` | identity `AgentProvisioningService.failProvisioning` | none in repo |
| `policy.created` | `PolicyCreated` | policy-engine `PolicyCommandHandler` | none in repo |
| `policy.violation-detected` | `PolicyViolationDetected` | policy-engine `PolicyEvaluationService` | none in repo |
| `payment.requested` | `PaymentRequested` | payment-execution `PaymentCreationService.create` | payment-execution `PaymentExecutionTrigger` (starts Temporal saga) |
| `payment.status-changed` | `PaymentStatusChanged` | payment-execution `PaymentStatusService.apply` | none in repo (status broadcast/audit) |
| `screening.requested` | `PaymentScreeningRequested` | payment-execution `CompliancePortAdapter.publishScreeningRequest` | compliance `ScreeningRequestedListener` |
| `screening.completed` | `ScreeningCompleted` | compliance `ScreeningRequestHandler.handle` | payment-execution `PaymentSignalListener.onScreeningCompleted` |
| `screening.approved` | `ScreeningApproved` | compliance (hold-review approval path) | payment-execution `PaymentSignalListener.onScreeningApproved` |
| `screening.rejected` | `ScreeningRejected` | compliance (hold-review rejection path) | payment-execution `PaymentSignalListener.onScreeningRejected` |
| `transfer.confirmed` | `TransferConfirmed` | settlement `TransferNotificationHandler` via `SettlementEventFactory` | payment-execution `PaymentSignalListener.onTransferConfirmed` |
| `transfer.reverted` | `TransferReverted` | settlement `TransferNotificationHandler` via `SettlementEventFactory` | payment-execution `PaymentSignalListener.onTransferReverted` |

> "none in repo" means no in-repository `@KafkaListener` subscribes to that topic today. These are still real, published events — emitted for downstream consumers (e.g. a future audit-ledger service) and on-chain projection — but no current ArcPay service consumes them.

### 5.2 Event payload shapes (selected)

The cross-service events that actually drive sagas:

```java
public record PaymentRequested(
        UUID paymentId, UUID agentId, UUID ownerId, String walletId, String idempotencyKey,
        String recipientAddress, BigDecimal amount, String currency, String memo,
        Map<String, String> metadata, Instant requestedAt) {
    public static final String TOPIC = "payment.requested";
}

public record PaymentScreeningRequested(
        UUID paymentId, UUID agentId, String recipientAddress,
        BigDecimal amount, String currency, Instant requestedAt) {
    public static final String TOPIC = "screening.requested";
}

public record ScreeningCompleted(
        UUID paymentId, UUID agentId, Verdict verdict, int riskScore,
        List<ScreeningCheck> checks, UUID listVersionId, Instant screenedAt) {
    public static final String TOPIC = "screening.completed";
}
```

### 5.3 Settlement events are a sealed family

Settlement is the only service whose API events form a sealed hierarchy. `SettlementEvent` is a sealed interface; `SettlementEventFactory` decides which concrete event (if any) to emit from a transfer's terminal state:

```java
public sealed interface SettlementEvent permits TransferConfirmed, TransferReverted {
    UUID paymentId();
}
```

```java
public Optional<SettlementEvent> eventFor(SettlementTransaction transaction) {
    return switch (transaction.state()) {
        case COMPLETED -> Optional.of(toConfirmed(transaction));
        case FAILED, DENIED, CANCELLED -> Optional.of(toReverted(transaction));
        case INITIATED, QUEUED, SENT, CONFIRMED, STUCK -> Optional.empty();
    };
}
```

Non-terminal states return `Optional.empty()`, so no event is published until the transfer truly settles. `TransferNotificationHandler.handle` calls `eventFactory.eventFor(updated).ifPresent(eventPublisher::publish)`.

### 5.4 Naming conventions

| Convention | Pattern | Examples in repo |
|------------|---------|------------------|
| Topic name | `{entity}.{kebab-past-tense}` | `agent.wallet-provisioned`, `payment.status-changed`, `screening.completed` |
| Event class | `{Entity}{PastTenseVerb}` | `AgentWalletProvisioned`, `PaymentStatusChanged`, `ScreeningCompleted` |
| TOPIC constant | matches the topic string | `"agent.wallet-provisioned"` |
| Timestamp field | `Instant {verb}At` | `provisionedAt`, `changedAt`, `screenedAt` |

---

## 6. Application Configuration

Each service carries an identical-shape `namastack.outbox` block and a `spring.kafka` block. The values are uniform across services; only the table prefix, consumer group, and trusted packages differ.

### 6.1 namastack.outbox block (identity, representative)

```yaml
namastack:
  outbox:
    poll-interval: 2000
    batch-size: 20
    jdbc:
      table-prefix: "agentidentity_"
      schema-initialization:
        enabled: false
    retry:
      policy: exponential
      max-retries: 5
      exponential:
        initial-delay: 1000
        max-delay: 60000
        multiplier: 2.0
```

| Property | Value | Why |
|----------|-------|-----|
| `poll-interval` | `2000` ms | Poller checks for `PENDING` records every 2s — latency vs. DB load trade-off. |
| `batch-size` | `20` | Records drained per poll cycle; bounds Kafka burst pressure. |
| `jdbc.table-prefix` | `"{service}_"` | MUST match the Flyway prefix exactly, trailing underscore included. |
| `schema-initialization.enabled` | `false` | Always false — schema is owned by Flyway, never auto-created. |
| `retry.policy` | `exponential` | Backoff on transient Kafka failure. |
| `retry.max-retries` | `5` | After 5 failures the record stays for inspection. |
| `retry.exponential.*` | `1000` / `60000` / `2.0` | 1s -> 2s -> 4s -> 8s -> 16s, capped at 60s. |

### 6.2 spring.kafka block

Producers serialize values as JSON, consumers deserialize JSON and trust a whitelist of event packages:

```yaml
spring:
  kafka:
    bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      value-serializer: org.springframework.kafka.support.serializer.JsonSerializer
    consumer:
      group-id: agent-identity-service
      auto-offset-reset: earliest
      key-deserializer: org.apache.kafka.common.serialization.StringDeserializer
      value-deserializer: org.springframework.kafka.support.serializer.JsonDeserializer
      properties:
        spring.json.trusted.packages: com.arcpay.identity.agentidentity.domain.event
```

| Service | consumer `group-id` | `spring.json.trusted.packages` |
|---------|---------------------|--------------------------------|
| identity | `agent-identity-service` | `com.arcpay.identity.agentidentity.domain.event` |
| policy-engine | `policy-engine` | `com.arcpay.policy.policyengine.domain.event` |
| compliance | `compliance` | `com.arcpay.compliance.domain.event` |
| payment-execution | `payment-execution` | `com.arcpay.payment.paymentexecution.domain.event, com.arcpay.compliance.domain.event, com.arcpay.settlement.domain.event` |
| settlement | `settlement` | `com.arcpay.settlement.domain.event` |

Payment-execution trusts three packages because it consumes its own events plus compliance (`ScreeningCompleted/Approved/Rejected`) and settlement (`TransferConfirmed/Reverted`) events — see Section 7.

### 6.3 No service declares spring-cloud-stream directly

The version catalog (`gradle/libs.versions.toml`) lists `spring-cloud-stream` aliases, but no service `build.gradle.kts` adds them as a dependency. Spring Cloud Stream still lands on the classpath transitively, which matters for the Boot-4 quirk in Section 8. Services use plain Spring Kafka (`@KafkaListener` + `KafkaTemplate`), not Spring Cloud Stream bindings.

---

## 7. Cross-Service Serialization (the type-header contract)

Events that cross a service boundary must deserialize to the **exact same class** on the consumer. ArcPay achieves this without a schema registry by (a) putting cross-service events in shared `-api` modules and (b) relying on the JSON serializer's type header.

### WITHOUT vs WITH the shared -api module

```
+--------------------------------------+   +--------------------------------------+
| WITHOUT a shared -api module          |  | WITH the -api module on both sides    |
+--------------------------------------+   +--------------------------------------+
| compliance emits ScreeningCompleted   |  | ScreeningCompleted lives in           |
|   (its own internal class)            |  |   compliance-api/.../domain/event     |
| JsonSerializer writes __TypeId__ =    |  | payment-execution depends on          |
|   com.arcpay.compliance...Completed   |  |   project(":compliance:compliance-api")|
|                                       |  | same FQCN on both classpaths          |
| payment-execution has no such class   |  | JsonDeserializer reads __TypeId__,    |
|   -> ClassNotFound on deserialize     |  |   resolves the identical class         |
| consumer dies on every message        |  | trusted.packages allows the package   |
+--------------------------------------+   +--------------------------------------+
```

Payment-execution's build proves the dependency:

```kotlin
implementation(project(":compliance:compliance-api"))
implementation(project(":settlement:settlement-api"))
```

The `JsonSerializer` writes the producing class's fully-qualified name into the `__TypeId__` Kafka header; the consumer's `JsonDeserializer` reads it and instantiates that exact class, provided the package is in `spring.json.trusted.packages`. Because the producer and consumer compile against the same `-api` artifact, the FQCN matches byte-for-byte. The event records also share their `TOPIC` constant, so producer and consumer agree on the topic name from one source.

### Compliance: ErrorHandlingDeserializer + DLT

Compliance is the one service that wraps its deserializers in `ErrorHandlingDeserializer` so a poison message cannot crash the consumer:

```yaml
consumer:
  group-id: compliance
  key-deserializer: org.springframework.kafka.support.serializer.ErrorHandlingDeserializer
  value-deserializer: org.springframework.kafka.support.serializer.ErrorHandlingDeserializer
  properties:
    spring.deserializer.key.delegate.class: org.apache.kafka.common.serialization.StringDeserializer
    spring.deserializer.value.delegate.class: org.springframework.kafka.support.serializer.JsonDeserializer
    spring.json.trusted.packages: com.arcpay.compliance.domain.event
```

It pairs this with a `DefaultErrorHandler` in `ScreeningConsumerErrorConfig` that retries (exponential, 3 attempts, 1s -> 5s) then routes failures to a dead-letter topic named `{topic}.dlt`:

```java
static final String DLT_SUFFIX = ".dlt";

var recoverer = new DeadLetterPublishingRecoverer(
        dltTemplates(kafkaTemplate),
        (record, exception) -> new TopicPartition(record.topic() + DLT_SUFFIX, -1));
...
errorHandler.addNotRetryableExceptions(MalformedAddressException.class, DeserializationException.class);
```

`MalformedAddressException` and `DeserializationException` are non-retryable — they go straight to the DLT (a malformed address will never become valid by retrying). A Micrometer counter `compliance.screening.dlt` increments on each record that is recovered to the DLT.

---

## 8. Spring Boot 4 / Spring Cloud Stream Compatibility Quirk

Spring Cloud Stream is on the classpath transitively (Section 6.3). On Spring Boot 4 with Spring Cloud 2025.1.x, the stream auto-configuration triggers a context-startup failure when a service has no functional bindings — the failure surfaces as an NPE in `BindingServiceProperties`. ArcPay does not use Stream bindings (it uses plain `@KafkaListener`), so the fix is to exclude the offending auto-configurations in the test profiles that boot a full context.

```yaml
spring:
  autoconfigure:
    exclude:
      - org.springframework.cloud.stream.config.BindingServiceConfiguration
      - org.springframework.cloud.stream.function.FunctionConfiguration
      - org.springframework.cloud.stream.config.BindersHealthIndicatorAutoConfiguration
      - org.springframework.cloud.stream.config.BindingsEndpointAutoConfiguration
      - org.springframework.cloud.stream.config.ChannelsEndpointAutoConfiguration
```

These exclusions appear in the integration-test and business-test profiles of the two services whose tests boot a full Kafka-backed context:

| File | Has the cloud-stream exclusion |
|------|--------------------------------|
| `payment-execution/.../integration-test/resources/application-test.yml` | yes |
| `payment-execution/.../business-test/resources/application-test.yml` | yes |
| `settlement/.../integration-test/resources/application-test.yml` | yes |
| `settlement/.../business-test/resources/application-test.yml` | yes |

> Per the project memory note "Spring Cloud Stream SB4": the NPE in `BindingServiceProperties` on Boot 4 requires excluding these auto-configs. The related note "Spring Cloud 2025.1 Boot-4 train" is why the pin is `2025.1.1`, not `2025.0.0`.

### Test-only outbox tuning

Tests also re-tune the outbox and Kafka. The payment-execution integration-test profile keeps completed outbox records so assertions can inspect them, uses a random consumer group to isolate runs, and caps the Hikari pool so many full-context test classes don't exhaust Postgres connections:

```yaml
spring:
  datasource:
    hikari:
      maximum-pool-size: 4
      minimum-idle: 1
  kafka:
    consumer:
      group-id: payment-execution-test-${random.uuid}
namastack:
  outbox:
    enabled: true
    processing:
      delete-completed-records: false
```

> Per the memory note "Namastack Flyway ordering": the outbox `OutboxInstanceRegistry` initializes before Flyway in some contexts, so the outbox is configured carefully in test profiles (e.g. identity's integration test sets only `namastack.outbox.enabled: true`). And "Integration-test Hikari exhaustion": full-context `@SpringBootTest` classes each hold their own pool, so the pool is bounded in test YAML.

---

## 9. End-to-End Flow: Agent Provisioning

This is the canonical "DB save -> outbox event -> Kafka -> Temporal workflow" path. A registration request becomes an active, wallet-bearing, on-chain agent through a sequence of outbox-backed events.

```
  POST /agents (owner)                          identity service
        |
        v
  AgentCommandHandler.registerAgent  @Transactional
        |  agentRepository.save(agent)            -- agents row INSERT
        |  eventPublisher.publish(
        |     AgentRegistrationRequested(...))     -- agentidentity_outbox_record INSERT
        |                                              (SAME transaction)
        v  commit
  +--------------------------------------------------------------+
  | namastack poller (2s)  drains record -> Kafka                |
  +--------------------------------------------------------------+
        |  topic = agent.registration-requested, key = agentId
        v
  AgentProvisioningTrigger  @KafkaListener(AgentRegistrationRequested.TOPIC)
        |  starts Temporal workflow:
        |  AgentProvisioningWorkflow.workflowId(agentId), queue=AgentIdentityTaskQueue
        |  (WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE -> idempotent)
        v
  +---------------------------- Temporal saga -------------------------------+
  |  completeWalletCreation  -> publish AgentWalletProvisioned               |
  |       (Circle wallet created; agent.wallet-provisioned)                  |
  |  completeOnChainRegistration -> publish AgentOnChainRegistered           |
  |                              -> publish AgentActivated                   |
  |       (web3j AgentRegistry tx; agent.on-chain-registered, agent.activated)|
  |  on failure -> failProvisioning -> publish AgentProvisioningFailed       |
  +-------------------------------------------------------------------------+
```

Each `complete*` step is itself an `@Transactional` method that saves agent state and publishes its event through the same MANDATORY-propagation outbox path. The trigger swallows `WorkflowExecutionAlreadyStarted`, so a duplicate Kafka delivery (at-least-once) does not start a second saga — the consumer is idempotent at the workflow-ID level.

---

## 10. End-to-End Flow: Payment Execution

The payment path spans four services and uses both outbox events (to start the saga and to broadcast) and Temporal **signals** (to feed async results back into a running workflow). Note the asymmetry: `payment.requested` *starts* a workflow, while the compliance and settlement results *signal* an already-running workflow.

```
  POST /payments (agent)                         payment-execution service
        |
        v
  PaymentCreationService.create  @Transactional
        |  paymentRepository.save(pending)           -- payment row INSERT
        |  if created: eventPublisher.publish(PaymentRequested)  -- outbox INSERT
        v  commit  (idempotent: replay of same idempotencyKey skips publish)
  +-----------------------------------------------------------------+
  | poller -> Kafka topic payment.requested (key = paymentId)       |
  +-----------------------------------------------------------------+
        |
        v
  PaymentExecutionTrigger  @KafkaListener(PaymentRequested.TOPIC,
                                          group=...-payment-trigger)
        |  start PaymentExecutionWorkflow.workflowId(paymentId)
        v
  +------------------------- PaymentExecutionWorkflow ------------------------+
  |  (1) request screening                                                   |
  |        CompliancePortAdapter.publishScreeningRequest                     |
  |          -> publish PaymentScreeningRequested  (topic screening.requested)|
  |              |                                                           |
  |              v   compliance service                                      |
  |        ScreeningRequestedListener -> ScreeningRequestHandler @Transactional|
  |          screen + persist + publish ScreeningCompleted                   |
  |              (HOLD also writes a HoldReview row)                         |
  |              |                                                           |
  |              v   topic screening.completed  (key = paymentId)            |
  |        PaymentSignalListener.onScreeningCompleted                        |
  |          -> workflow.onScreeningResult(signal)   <-- Temporal SIGNAL     |
  |                                                                          |
  |        (HOLD path: officer approves/rejects -> screening.approved /      |
  |         screening.rejected -> onReviewDecision signal)                   |
  |                                                                          |
  |  (2) execute transfer (settlement via Circle/Arc)                       |
  |        settlement TransferNotificationHandler @Transactional            |
  |          SettlementEventFactory.eventFor(state):                        |
  |            COMPLETED -> publish TransferConfirmed (topic transfer.confirmed)|
  |            FAILED/DENIED/CANCELLED -> publish TransferReverted           |
  |              |                                                           |
  |              v                                                          |
  |        PaymentSignalListener.onTransferConfirmed/Reverted               |
  |          -> workflow.onChainResult(signal)       <-- Temporal SIGNAL     |
  |                                                                          |
  |  (3) each state change: PaymentStatusService.moveTo/reject/fail/complete |
  |        @Transactional -> private apply(): save + publish PaymentStatusChanged|
  |        (topic payment.status-changed)                                    |
  +-------------------------------------------------------------------------+
```

Key points grounded in the code:

- **Per-listener consumer groups.** `PaymentSignalListener` gives each `@KafkaListener` its own group suffix (`-screening-result`, `-review-approved`, `-review-rejected`, `-transfer-confirmed`, `-transfer-reverted`) and `PaymentExecutionTrigger` uses `-payment-trigger`. Distinct groups mean each signal stream is consumed independently and offsets are tracked separately, so one slow signal type cannot block another. Identity and compliance, by contrast, use the default application group-id for their single listener.
- **Signals are best-effort to a live workflow.** `PaymentSignalListener.signal(...)` catches `WorkflowNotFoundException` and logs "No running workflow to signal ... dropping signal" — a result arriving after the workflow already finished is dropped rather than crashing the consumer.
- **`PaymentStatusChanged` has no in-repo consumer.** It is a broadcast emitted on every state transition (built into `PaymentTransition.event()` by the state machine) for downstream/audit consumers, not a saga driver.

---

## 11. Quick Reference

### Key Files

| Path | What it is |
|------|------------|
| `platform-infra/src/main/java/com/arcpay/platform/infrastructure/messaging/AbstractOutboxEventPublisher.java` | Shared write side: `@Transactional(MANDATORY)`, reflective key resolution, eventId in context |
| `platform-infra/src/main/java/com/arcpay/platform/infrastructure/messaging/AbstractOutboxHandler.java` | Shared drain side: `@OutboxHandler`, topic by reflection, sync Kafka send, X-Event-Id header |
| `platform-infra/src/main/java/com/arcpay/platform/infrastructure/messaging/OutboxHeaders.java` | `X-Event-Id` header + `eventId` context-key constants |
| `identity/.../infrastructure/messaging/OutboxEventPublisher.java` | identity publisher (`agentId`, `ownerId`) |
| `identity/.../infrastructure/messaging/AgentIdentityOutboxHandler.java` | identity handler |
| `identity/.../application/stream/AgentProvisioningTrigger.java` | consumes `agent.registration-requested`, starts Temporal saga |
| `compliance/.../application/stream/ScreeningRequestedListener.java` | consumes `screening.requested` |
| `compliance/.../application/stream/ScreeningRequestHandler.java` | screens + publishes `screening.completed` |
| `compliance/.../infrastructure/messaging/ScreeningConsumerErrorConfig.java` | retry + DLT (`{topic}.dlt`) error handler |
| `payment-execution/.../application/stream/PaymentExecutionTrigger.java` | consumes `payment.requested`, starts saga |
| `payment-execution/.../application/stream/PaymentSignalListener.java` | consumes screening + transfer events, signals the workflow |
| `payment-execution/.../infrastructure/messaging/CompliancePortAdapter.java` | publishes `screening.requested` |
| `settlement/.../domain/SettlementEventFactory.java` | maps transfer terminal state -> `TransferConfirmed`/`TransferReverted` |
| `settlement/.../domain/TransferNotificationHandler.java` | publishes settlement events |
| `{service}/.../domain/event/*.java` and `{service}-api/.../domain/event/*.java` | the event records (see catalog) |
| `{service}/.../resources/db/migration/V*__*create_outbox_tables.sql` | the three outbox tables per service |
| `docs/standards/namastack-outbox.md` | intent/standards (note: documents older namastack 1.1.0) |

### Topic / Producer / Consumer cheat-sheet

| Topic | Producer service | Consumer service |
|-------|------------------|------------------|
| `owner.registered` | identity | (none in repo) |
| `agent.registration-requested` | identity | identity (trigger) |
| `agent.wallet-provisioned` | identity | (none in repo) |
| `agent.on-chain-registered` | identity | (none in repo) |
| `agent.activated` | identity | (none in repo) |
| `agent.deactivated` | identity | (none in repo) |
| `agent.reactivated` | identity | (none in repo) |
| `agent.metadata-updated` | identity | (none in repo) |
| `agent.policy-updated` | identity | (none in repo) |
| `agent.provisioning-failed` | identity | (none in repo) |
| `policy.created` | policy-engine | (none in repo) |
| `policy.violation-detected` | policy-engine | (none in repo) |
| `payment.requested` | payment-execution | payment-execution (trigger) |
| `payment.status-changed` | payment-execution | (none in repo) |
| `screening.requested` | payment-execution | compliance |
| `screening.completed` | compliance | payment-execution |
| `screening.approved` | compliance | payment-execution |
| `screening.rejected` | compliance | payment-execution |
| `transfer.confirmed` | settlement | payment-execution |
| `transfer.reverted` | settlement | payment-execution |

### Per-service outbox knobs

| Service | Table prefix | Publisher key chain | Consumer group-id |
|---------|--------------|---------------------|-------------------|
| identity | `agentidentity_` | `agentId`, `ownerId` | `agent-identity-service` |
| policy-engine | `policyengine_` | `agentId` | `policy-engine` |
| compliance | `compliance_` | `paymentId` | `compliance` |
| payment-execution | `paymentexecution_` | `paymentId` | `payment-execution` (+ per-listener suffixes) |
| settlement | `settlement_` | `paymentId` | `settlement` |

### Config cheat-sheet (uniform across services)

| Key | Value |
|-----|-------|
| `namastack.outbox.poll-interval` | `2000` ms |
| `namastack.outbox.batch-size` | `20` |
| `namastack.outbox.jdbc.schema-initialization.enabled` | `false` (Flyway owns schema) |
| `namastack.outbox.retry.policy` | `exponential` (max 5, 1s -> 60s, x2.0) |
| `spring.kafka.producer.value-serializer` | `JsonSerializer` |
| `spring.kafka.consumer.value-deserializer` | `JsonDeserializer` (compliance: `ErrorHandlingDeserializer`) |
| `spring.kafka.consumer.auto-offset-reset` | `earliest` |

### Glossary

| Term | Meaning |
|------|---------|
| Transactional outbox | Pattern: write the event to a DB table in the same TX as the state change; a poller publishes it later. Solves the dual-write problem. |
| `@Transactional(MANDATORY)` | Propagation that requires an existing transaction; the outbox publisher uses it so events always join the caller's TX. |
| Namastack | `io.namastack:namastack-outbox-starter-jdbc` (1.6.0) — the JDBC outbox library with poller, retry, partitioning, and instance failover. |
| `@OutboxHandler` | Namastack annotation marking the method the poller calls to drain each record (here: send to Kafka). |
| Outbox record / instance / partition | The three tables: pending events, live app instances, and partition-to-instance assignment. |
| TOPIC constant | `public static final String TOPIC` on every event record; the handler reads it reflectively to pick the Kafka topic. |
| `-api` module | Per-service module holding cross-service event records so producer and consumer share the exact FQCN for JSON deserialization. |
| `X-Event-Id` | Kafka header carrying a per-publish UUID for consumer-side deduplication; sourced from the outbox `eventId` context. |
| At-least-once | Delivery guarantee: an event may be delivered more than once, so consumers must be idempotent. |
| DLT | Dead-letter topic (`{topic}.dlt`); compliance routes unrecoverable screening messages there. |
| Temporal signal | An async message into a running workflow (used by `PaymentSignalListener`), distinct from an event that *starts* a workflow. |
