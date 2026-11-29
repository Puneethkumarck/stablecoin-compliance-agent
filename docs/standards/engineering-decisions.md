# Engineering Decisions (ADR-001..ADR-023)

> These are the engineering-standard decisions for this project. They are numbered ADR-0NN (3 digits). Project/product decisions live in `../adr/NNNN-*.md` (4 digits) and take precedence where they conflict.

> Agents: use these as the authoritative engineering reference for the Stablecoin Regulation Compliance Agent: two Java 25 / Spring Boot 4.2 deployables (the ingester and Answering, project ADR [0019](../adr/0019-two-deployables-ingester-and-answering.md)) following Hexagonal Architecture. ADRs marked **Not adopted** are kept only as stubs so numbering stays stable; do not apply them.

For implementation patterns see [backend-patterns-template.md](backend-patterns-template.md). For the full doc index see [README.md](README.md).

### ADR Index

| ADR | Topic | Status | When to Apply |
|-----|-------|--------|---------------|
| 001 | Gradle as Build System | Adopted with changes | Always — Gradle Kotlin DSL, one build with two deployables |
| 002 | Java Records for Domain Model | Adopted with changes | Always — records with `@Builder(toBuilder = true)`, immutable transitions |
| 003 | Hexagonal Architecture | Adopted | Always — layer separation enforced by ArchUnit |
| 004 | Command Handlers in Domain | Adopted | When using CQRS-style command/query separation |
| 005 | `@Transactional` on Handlers (was TransactionalProxy) | Adopted with changes | Always — transaction boundary on the handler method |
| 006 | Outbox Pattern for Event Publishing | Adopted with changes | Every event the ingester publishes — namastack outbox to Kafka |
| 007 | Multi-Tenancy via Composite Keys | Adopted with changes | Tenant-scoped data only (Questions, Answer records, Profiles) |
| 008 | Exception Hierarchy | Adopted with changes | Always — plain domain exceptions, codes and statuses assigned in the handler, one prefix |
| 009 | Standard Error Response (ApiError) | Adopted with changes | Always — consistent API error format |
| 010 | Pessimistic Locking | Adopted | When concurrent writes to same entity must be serialized |
| 011 | UUID v7 | Adopted | Time-sorted IDs for entities the database creates. Not for Versions, Provisions or Passages, whose identity is deterministic (project ADR 0020) |
| 012 | Spring Cloud Stream | Not adopted | — (plain Spring Kafka: `KafkaTemplate`, `@KafkaListener`) |
| 013 | OpenFeign for Inter-Service Communication | Not adopted | — (outbound HTTP uses `RestClient`) |
| 014 | Temporal for Long-Running Workflows | Not adopted | — |
| 015 | Spring State Machine | Not adopted | — (see ADR-002) |
| 016 | Database Decisions | Adopted with changes | Always — PostgreSQL + pgvector + full-text + Flyway |
| 017 | Observability Stack | Adopted with changes | Always — metrics, tracing, logging |
| 018 | Feature Flags via Port Interface | Adopted | When feature flags are needed |
| 019 | MapStruct for Object Mapping | Adopted | Always — compile-time mapping |
| 020 | Redis for Caching and Session | Not adopted | — |
| 021 | AWS Cloud Infrastructure | Not adopted | — |
| 022 | Distributed Job Locking (ShedLock) | Adopted with changes | When scheduled jobs run across replicas (stage 2) |
| 023 | Sealed Interfaces | Adopted | When modeling closed type hierarchies |

---

## ADR-001: Gradle as Build System

**Status:** Adopted with changes. Gradle **Kotlin DSL** (`build.gradle.kts`) and Spring Boot 4.2. One repository and one Gradle build with four modules: two Spring Boot deployables (`ingester`, `answering`) and their contract libraries (`ingester-api`, `answering-api`). There is no shared domain module (project ADR [0019](../adr/0019-two-deployables-ingester-and-answering.md)).

**Context:** The backend needs a build system that handles dependency management, incremental compilation, and consistent dependency versions.

**Decision:** Use Gradle (Kotlin DSL) with the `io.spring.dependency-management` plugin and Spring Boot 4.2 plugin.

**Implementation:** the plugins are applied through convention plugins in the `build-logic` included build. Their versions come from the version catalog, and no build file declares a version inline.
```kotlin
// build-logic/build.gradle.kts
dependencies {
    implementation(libs.spring.boot.gradle.plugin)            // 4.2.0
    implementation(libs.spring.dependency.management.plugin)  // 1.1.7
}

// build-logic/src/main/kotlin/sca.java-conventions.gradle.kts
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

// ingester/build.gradle.kts
plugins {
    id("sca.spring-boot-deployable")
}
```

**Consequences:**
- Faster incremental builds than Maven
- `dependencyManagement` block centralizes version control (Spring Boot and Spring AI BOMs)
- Version catalog (`gradle/libs.versions.toml`) recommended for dependency version management

---

## ADR-002: Java Records for Domain Aggregates and Value Objects

**Status:** Adopted with changes. Records with `@Builder(toBuilder = true)` and immutable transitions (methods return a new instance) are the standard for all domain models, including those with a lifecycle; never classes driven by a StateMachine (see ADR-015). Answer records have no transitions at all (project ADR [0009](../adr/0009-answer-records-are-immutable.md)).

**Context:** Domain models require immutability to enforce business invariants. Traditional classes with Lombok `@Data` or `@Value` still allow mutation via reflection and create ambiguity about intent.

**Decision:** Use Java records for all aggregates, value objects, commands, and domain events. Use `@Builder` or `@Builder(toBuilder = true)` from Lombok for construction.

**Implementation:**
```java
@Builder(toBuilder = true)
public record Version(
    VersionId id, InstrumentId instrumentId, Fingerprint fingerprint,
    EffectivePeriod effectivePeriod, ReviewStatus reviewStatus,
    Instant updatedAt
) {

    public Version {
        Objects.requireNonNull(id);
        Objects.requireNonNull(instrumentId);
        Objects.requireNonNull(fingerprint);
    }

    public Version rejected(Reviewer reviewer, String reason, Instant at) { ... }
    public boolean isEffectiveOn(LocalDate asOfDate) { ... }
    public void assertNotRejected() { ... }
}
```

**Why `@Builder` on records:** Records have constructors but no partial construction. `@Builder` provides fluent API for optional fields, and `toBuilder = true` enables immutable mutation: `version.toBuilder().reviewStatus(REVIEWED).build()`.

**Consequences:**
- Value-based equality out of the box — no manual `equals()`/`hashCode()`
- Business logic lives in the record via methods (`assertNotBlocked()`, `overdrawn()`)
- Compact constructor enforces invariants at creation time
- `@SuperBuilder` used for inherited command hierarchies

---

## ADR-003: Hexagonal Architecture with Pragmatic Domain Layer

**Status:** Adopted

**Context:** Business logic must be testable without framework dependencies. Pure hexagonal architecture demands a framework-free domain layer, but domain services and command handlers require dependency injection.

**Decision:** Apply hexagonal architecture with a pragmatic split:
- **Records** (aggregates, value objects, commands, events) — framework-free, only `@Builder`
- **Classes** (domain services, command handlers) — Spring-managed with `@Component`, `@Service`, `@RequiredArgsConstructor`, `@Slf4j`
- **No JPA annotations** in the domain layer — ever

**Implementation:**
```
Domain Layer:
  Records: @Builder only (EffectivePeriod, Version, CreateQuestionCommand, QuestionStatusEvent)
  Classes: @Component/@Service + @RequiredArgsConstructor (QuestionService, QuestionCommandHandler)
  Interfaces: Plain Java (QuestionRepository, EventPublisher<T>)

Infrastructure Layer:
  JPA entities: @Entity, @Table, @Column, @MappedSuperclass
  Adapters: @Repository implementations of domain interfaces
  Mappers: MapStruct @Mapper(componentModel = SPRING)
```

**Consequences:**
- Domain records are fully testable without Spring context
- Domain services require Spring for DI but are testable with `@ExtendWith(MockitoExtension.class)`
- JPA entity ↔ domain record mapping handled by MapStruct — compile-time safe, zero reflection

---

## ADR-004: Command Handlers in the Domain Layer

**Status:** Adopted

**Context:** Command handlers contain business orchestration logic (load aggregate, validate, mutate, publish events). They could live in an "application" layer or the "domain" layer.

**Decision:** Place command handlers in the domain layer, co-located with their aggregates.

**Implementation:**
```
domain/
  question/
    Question.java                 (record)
    QuestionService.java          (@Service)
    QuestionCommandHandler.java   (@Component)
  review/
    model/ReviewLogEntry.java     (record)
    ReviewService.java            (@Service)
    ReviewEventHandler.java       (@Component)
  command/
    CommandHandler.java           (interface)
```

**Routing pattern:** List-based polymorphic routing. Spring auto-collects all `@Component` processors implementing a common interface. Each processor decides via `shouldProcess()` whether it handles the change.

```java
@Component
@RequiredArgsConstructor
public class ReviewEventHandler {
    private final List<ReviewChangeProcessor> reviewChangeProcessors;

    private void processReviewChange(ReviewChange reviewChange) {
        reviewChangeProcessors.forEach(processor -> processor.process(reviewChange));
    }
}
```

**Consequences:**
- Handlers are co-located with the aggregates they operate on
- No separate "application" layer for use cases — domain layer IS the use case layer
- Application layer contains only controllers, exception handlers, validators, and webhook handlers

---

## ADR-005: TransactionalProxy over @Transactional

**Status:** Adopted with changes. `@Transactional` goes directly on command handler methods; the `TransactionalProxy` pattern is dropped. The heading is kept for stable numbering.

**Context:** Transaction boundaries must be explicit and easy to find. Ingesting a Version and writing an Answer record must each commit atomically.

**Decision:** Put `@Transactional` on the public `handle(...)` method of each command handler (and `@Transactional(readOnly = true)` on query handlers). Do not put it on repositories, adapters, controllers, or private methods.

**Implementation:**
```java
@Component
@RequiredArgsConstructor
public class RecordAnswerCommandHandler {

    @Transactional
    public AnswerRecord handle(RecordAnswerCommand command) {
        // ... business logic within one transaction
    }
}
```

**Consequences:**
- One place to look for each transaction boundary: the handler method
- Unit tests call the handler directly with mocked ports; no Spring context or proxy test double needed
- JPA open-in-view stays `false` (ADR-016), so lazy loading outside the handler fails fast
- Self-invocation does not start a transaction; call handlers only through their Spring bean

---

## ADR-006: Outbox Pattern for Event Publishing

**Status:** Adopted with changes (project ADR [0022](../adr/0022-events-over-kafka-with-version-bundles.md)). The ingester publishes every event through the **namastack transactional outbox** to **Kafka**. Only the ingester produces events; Answering consumes them and produces only to its own dead-letter topics.

**Decision:** The outbox row is written in the same transaction as the pipeline state change it describes (`@Transactional(propagation = MANDATORY)` on the publisher), and a handler drains it to Kafka with retries. Version events are keyed by Official identifier (source events by Official source, rebuild events by rebuild id), carry an `X-Event-Id` header for skipping duplicates, and live as records in `ingester-api`. Outbox tables are created by Flyway, and the outbox retries with capped backoff and no retry limit. The consumer records each event in an inbox table; a database-driven loader processes each Instrument in order and parks one whose event fails. A dead-letter topic takes only messages that cannot be deserialized as an event: an unreadable or null value, or a missing or non-UUID `X-Event-Id`. Every other consumer failure is retried without limit, and the partition waits.

**Details:** [system design](../design/system-design.md) §3 and the [ArcPay outbox reference](../reference/arcpay-events-outbox-kb.md). namastack outbox 2.0.0 is pinned, with the checks recorded in PRD §9 (#5).

---

## ADR-007: Multi-Tenancy via Composite Primary Keys

**Status:** Adopted with changes. Applies only to tenant-scoped data (Questions, Answer records, Profiles), which carries a Tenant from day one. The Library (Sources, Versions, Passages, Snapshots) is shared and not tenant-scoped (project ADR [0010](../adr/0010-shared-library-tenant-scoped-user-data.md)).

**Context:** When multiple tenants share the same deployment, data isolation must be enforced at the database level, not just application logic.

**Decision:** Embed `tenant_id` in the primary key of every tenant-scoped entity using `@EmbeddedId` with a `TenantedUuid` composite key. Shared Library entities carry no `tenant_id` and are keyed by their deterministic identity within a Generation (project ADR [0020](../adr/0020-version-identity-is-normalised-text-fingerprint.md)), not by a generated UUID.

**Implementation:**
```java
@Embeddable
public class TenantedUuid extends TenantedId implements Serializable {
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
}

@MappedSuperclass
public abstract class TenantedId implements Serializable {
    @Column(name = "tenant_id")
    protected UUID tenantId;
}

@MappedSuperclass
public abstract class TenantedUuidEntity {
    @EmbeddedId
    protected TenantedUuid id;
    @Version
    protected Long version;
}
```

Every repository method for tenant-scoped data takes `TenantId`:
```java
public interface AnswerRecordRepository {
    Optional<AnswerRecord> getByTenantIdAndId(TenantId tenantId, AnswerRecordId id);
    List<AnswerRecord> findByTenantId(TenantId tenantId, Pageable pageable);
}
```

Answer records are insert-only (project ADR [0009](../adr/0009-answer-records-are-immutable.md)); their entities need no `@Version` and their repository exposes no update method.

**Consequences:**
- Impossible to accidentally query across tenants — composite key enforces scope
- Partition-friendly — composite key aligns with database sharding by tenant
- Same UUID can exist in different tenants
- Single datasource — tenancy at the application level, not DB level
- Library queries never filter by tenant; retrieval joins shared Library data with tenant-scoped user data only through tenant-keyed records

---

## ADR-008: Exception Hierarchies (Not Used)

**Status:** Adopted with changes. Neither hierarchy is used. Domain exceptions are plain `RuntimeException` subclasses with a contextual message and no error code or HTTP status (coding-standards §2.6). Answering's `GlobalExceptionHandler` assigns each exception type one status and one code (coding-standards §3.2). The HTTP-oriented `ClientException`/`SystemException` pair was dropped in #4: it put `org.springframework.http.HttpStatus` in the domain, which the architecture rules forbid (testing-standards §10). The retryability-oriented hierarchy and `OutboxEventMappable` are dropped as well: events go through the outbox (ADR 0022), but exceptions are never mapped to events. Where a caller must decide whether to retry, a plain domain marker interface says so (backend-patterns-template §6.3).

**Context:** Two exception patterns are common: one HTTP-oriented and one retryability-oriented. Both put transport concerns (status, code) on the exception.

**Decision:** Keep exceptions free of codes and statuses, and map them in one place. Each deployable defines its own error codes in its own `ErrorCodes` class (there is no shared domain module), with its area fixed: `ING` for the ingester, `ANS` for Answering. Within a deployable, codes 0001-0049 are client errors and 0050+ are server errors, with numbers 1–9999.

**Error code convention:** `SCA-{AREA}-{NNNN}`, where `{AREA}` is `ING` or `ANS` (decided by the owner, 2026-11-28).

**Consequences:**
- Error codes are stable and searchable in logs and API responses
- The domain stays free of Spring's web types, and the mapping from exception to status and code is in one class
- The area keeps the two deployables' number ranges independent, so no cross-service coordination is needed

---

## ADR-009: Standard Error Response Shape (ApiError)

**Status:** Adopted with changes. One `ApiError` shape (with nested `Detail`) for the whole backend API, used by the web app, a future Slack bot and the SaaS version.

**Context:** API consumers need a consistent error response format across the whole API.

**Decision:** Define a standard `ApiError` record and use it for every error response.

**Standard ApiError** (in `answering-api`, coding-standards §7.4):
```java
@Builder
public record ApiError(String code, String status, String message, Detail details) {
    @Builder
    public record Detail(String documentLink, Map<String, List<String>> errors) {}
}
```

**Consequences:**
- Answering's one `GlobalExceptionHandler` maps every exception to `ApiError` (coding-standards §3.2). The ingester serves no API and has no handler (ADR 0019).
- The record lives in the public contract module, which stays free of Spring Boot and Jackson. Jackson serializes records through their canonical constructor, so the earlier `@Jacksonized` and `@NotNull` annotations were dropped (#4).

---

## ADR-010: Pessimistic Locking for Concurrent Write Operations

**Status:** Adopted

**Context:** Concurrent writes to the same entity can cause data inconsistency (e.g., two ingestion runs adding the same Version to a Source). Optimistic locking detects conflicts but requires retry logic.

**Decision:** Use `@Lock(LockModeType.PESSIMISTIC_WRITE)` for operations that must serialize writes. Use `@Version` (optimistic) for everything else.

**Implementation:**
```java
// JPA repository
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT v FROM VersionEntity v WHERE v.id = :id")
Optional<VersionEntity> findByIdForUpdate(@Param("id") GenerationScopedId id);

// Domain repository port
public interface VersionRepository {
    Version getAndLock(VersionId id);  // Delegates to findByIdForUpdate
}

// Command handler (two Reviewers acting on the same Version are serialised)
var version = versionRepository.getAndLock(command.versionId());
version.assertNotRejected();
var rejected = version.rejected(command.reviewer(), command.reason(), command.at());
versionRepository.save(rejected);
```

**Consequences:**
- One writer at a time per entity — deterministic, no retries needed
- Acceptable latency for critical operations (lock contention is low per-entity)
- Deadlock risk mitigated by consistent lock ordering

---

## ADR-011: UUID v7 (Time-Based Sortable IDs)

**Status:** Adopted

**Context:** UUID v4 (random) creates fragmented B-tree indexes. Auto-increment IDs require coordination in distributed systems.

**Decision:** Use UUID v7 via `TimebasedId` for entities that benefit from chronological ordering. Use standard UUID for entities where ordering is irrelevant.

**Implementation:**
```java
@Embeddable
public class TimebasedId implements Serializable {
    private UUID id;  // UUID v7 — timestamp in first 48 bits

    @Column(name = "created_at")
    private Instant createdAt;

    public Instant getTimestamp() { /* extract from UUID v7 */ }
}
```

**Dependency:** `com.github.f4b6a3:uuid-creator`

**Consequences:**
- Chronologically sortable without an extra `created_at` column
- B-tree indexes perform better (sequential inserts, not random)
- IDs are generated in the application without database coordination
- Unlike UUID v1, does not expose MAC address

---

## ADR-012: Spring Cloud Stream for Message Consumption

**Status:** Not adopted

**Reason:** Kafka is used through plain Spring Kafka (`KafkaTemplate`, `@KafkaListener`), as in the ArcPay reference. If Spring Cloud Stream reaches the classpath transitively on Spring Boot 4, exclude its auto-configurations.

---

## ADR-013: OpenFeign for Inter-Service Communication

**Status:** Not adopted

**Reason:** No Spring Cloud, and the two deployables never call each other (they are linked only by events). Outbound HTTP (official legal-text channels, model API) uses Spring Boot 4.2 `RestClient` (`RestTemplate` is deprecated).

---

## ADR-014: Temporal for Long-Running Workflows

**Status:** Not adopted

**Reason:** No Temporal; ingestion and answering are orchestrated by our own explicit code (project ADR [0007](../adr/0007-own-orchestration-spring-ai-for-plumbing-only.md)).

---

## ADR-015: Spring State Machine for Deterministic Workflows

**Status:** Not adopted

**Reason:** State changes are immutable record transitions on domain records (ADR-002), not Spring State Machine.

---

## ADR-016: Database Decisions

**Status:** Adopted with changes. PostgreSQL also holds pgvector and full-text indexes for hybrid retrieval (project ADR [0008](../adr/0008-hybrid-retrieval-in-postgres.md)); Answer records are insert-only, so update, UPSERT and per-row delete rules do not apply to them (project ADR [0009](../adr/0009-answer-records-are-immutable.md)). MySQL is not used.

**Context:** Legal texts, their Versions and Answer records require strong consistency, auditability, and flexible querying.

**Decisions:**

| Decision | Choice | Alternative Rejected |
|----------|--------|---------------------|
| Entity inheritance | `@MappedSuperclass` | `@Inheritance(JOINED)` — avoids JOIN overhead |
| Enum storage | `@Enumerated(STRING)` always | `ORDINAL` — brittle when enum order changes |
| Audit timestamps | `@CreationTimestamp`/`@UpdateTimestamp` (Hibernate) | Spring Data `@CreatedDate` — simpler, no auditing config |
| Delete strategy | Hard delete via `@Modifying @Query`; Answer records only as a whole Tenant, logged (ADR 0009) | Soft delete (`@Where`, `is_deleted`) — not used |
| Dynamic queries | `JpaSpecificationExecutor<T>` | Criteria API directly — specification pattern is cleaner |
| Pagination | Offset-based (`Page<Pageable>`) | Cursor-based (`Slice`) — not used |
| UPSERT | `@SQLInsert` with PostgreSQL `ON CONFLICT DO UPDATE` (never for Answer records) | Application-level check-then-insert — race condition prone |
| Persistable | `isNew() = true` for UPSERT entities | Default JPA merge — would UPDATE instead of INSERT |
| JSON columns | `@JdbcTypeCode(SqlTypes.JSON)` + `AttributeConverter` | Separate tables — JSON simpler for metadata |
| Flyway | Spring Boot auto-configuration (`spring-boot-starter-flyway`), migrating at startup | Programmatic `@Bean(initMethod = "migrate")` — only needed for per-schema isolation, and each deployable has one database and one schema. Auto-configuration orders Flyway only before beans Boot knows need the database (JPA, `JdbcTemplate`); other beans that touch it at startup, such as the namastack outbox, need explicit ordering with `@DependsOnDatabaseInitialization` or a `dependsOn`, and a test (#3, design D4) |
| JPA open-in-view | `false` (always) | `true` (default) — causes lazy-load issues |
| DDL mode | `validate` (production and tests), so Flyway alone owns the schema | `update` — unsafe for production; `create-drop` in tests — would hide a migration that doesn't match the entities |
| Connection pool | HikariCP (Spring Boot default) | Explicit config — defaults are sufficient |
| Datasource | Single | Multi-datasource — tenancy via composite keys instead (ADR-007) |
| Vector search | pgvector (≥ 0.8.7) in the same database, via Spring AI vector store | Separate vector database — one store to run and back up |
| Keyword search | PostgreSQL full-text (`tsvector` + GIN index) | Separate search engine (Elasticsearch, OpenSearch) |

---

## ADR-017: Observability Stack

**Status:** Adopted with changes. The Spring Cloud Stream `binders` health indicator is dropped (Stream is not used). Kafka and outbox health are in: outbox records pending and oldest failing age on the ingester; consumer lag, inbox depth, parked Instruments, and the dead-letter and retry counters on Answering. The error tracker is optional until stage 2.

**Context:** The backend must be observable in production — metrics, tracing, logging, and error tracking.

**Decision:**

| Concern | Technology | Implementation |
|---------|-----------|----------------|
| Metrics | Micrometer + Prometheus | `@Timed`, `@Counted` via AOP aspects. Endpoint: `/actuator/prometheus` |
| Tracing | Micrometer Tracing + OpenTelemetry bridge | `micrometer-tracing-bridge-otel` |
| Error tracking | Sentry (or similar) | `sentry-spring-boot-starter-jakarta` |
| Logging | SLF4J + Logback | `@Slf4j` on all classes. Structured with parameterized messages |
| Health probes | Spring Boot Actuator | Liveness: `livenessState`. Readiness: `readinessState` + `db` |

**Actuator endpoints exposed:**
```yaml
management:
  endpoints:
    web:
      exposure:
        include: health, info, loggers, metrics, prometheus
  metrics:
    distribution:
      percentiles:
        http.server.requests: 0.5, 0.9, 0.95, 0.99
      percentiles-histogram:
        http.server.requests: true
```

**Consequences:**
- Prometheus scrapes `/actuator/prometheus` — Grafana dashboards visualize
- Error tracker captures unhandled exceptions with context
- Default metric tags: `application` (from `spring.application.name`), `env` (from `ENVIRONMENT_NAME`)
- Histogram percentiles configured for latency monitoring (p50, p90, p95, p99)

---

## ADR-018: Feature Flags via Port Interface

**Status:** Adopted

**Context:** Feature flags control rollout of new functionality. Coupling directly to a vendor SDK (LaunchDarkly) prevents switching providers and complicates testing.

**Decision:** Define a `FeatureFlagClient` port interface in the domain layer. Implement via vendor-specific adapter (e.g., LaunchDarkly, Unleash).

**Implementation:**
```java
// Domain port
public interface FeatureFlagClient {
    String getFlagValue(String featureFlagKey, String defaultValue);
    Boolean getFlagValue(String featureFlagKey, Boolean defaultValue);
    Integer getFlagValue(String featureFlagKey, Integer defaultValue);
}

// Infrastructure adapter (e.g., LaunchDarkly, Unleash, config-based)
@RequiredArgsConstructor
public class VendorFeatureFlagClient implements FeatureFlagClient { ... }
```

**Consequences:**
- Domain code depends on `FeatureFlagClient` abstraction, not any vendor SDK
- Tests mock the interface — no vendor dependency in test classpath
- Can swap vendors (LaunchDarkly, Unleash, Split.io) without changing domain code
- Default values always required — service works if flag service is unavailable

---

## ADR-019: MapStruct for Object Mapping

**Status:** Adopted

**Context:** The three-layer pattern (Domain Record ↔ JPA Entity ↔ API DTO) creates significant mapping boilerplate.

**Decision:** Use MapStruct with Spring component model for all mapping.

**Implementation:**
```java
@Mapper(componentModel = ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface QuestionEntityMapper {
    QuestionEntity mapToEntity(Question domain);
    Question mapToDomain(QuestionEntity entity);
}

// Mapper composition
@Mapper(componentModel = ComponentModel.SPRING, uses = {CitationMapper.class, DateTimeMapper.class})
public interface AnswerResponseMapper { ... }

// Page mapping via default method
default Page<AnswerRecordResponse> toApi(Page<AnswerRecord> answerRecords) {
    return answerRecords.map(this::toApi);
}
```

**Consequences:**
- Compile-time type safety — mapping errors caught at build, not runtime
- Generated code is plain method calls — zero reflection overhead
- `componentModel = SPRING` makes mappers injectable Spring beans
- `unmappedTargetPolicy = IGNORE` suppresses noise for intentionally unmapped fields
- Mapper composition via `uses = {...}` for nested object mapping

---

## ADR-020: Redis for Caching and Session Management

**Status:** Not adopted

**Reason:** Redis is not in the stack (PRD section 9); both deployables use PostgreSQL only, and any caching need is decided when it arises.

---

## ADR-021: AWS Cloud Infrastructure

**Status:** Deferred to stage 2

**Reason:** Stage 1 runs locally on Docker Compose. The owner chose AWS for stage 2 (Claude through Bedrock, Archive in S3 with Object Lock; PRD decision 38, project ADR [0011](../adr/0011-staged-hosting-and-data-restriction.md)), but the stage 2 infrastructure and region are not designed yet. SQS/SNS are not used: events go over Kafka ([0022](../adr/0022-events-over-kafka-with-version-bundles.md)).

---

## ADR-022: Distributed Job Locking with ShedLock

**Status:** Adopted with changes. Applies to scheduled jobs in the ingester (fetchers, discovery queries, Archive integrity checks) and in Answering (Daily summary), not outbox polling; needed once stage 2 runs more than one instance of a deployable. Pipeline and Question workers claim work with `SELECT … FOR UPDATE SKIP LOCKED` instead of locks. Dependencies in Kotlin DSL.

**Context:** Scheduled background jobs (for example Library ingestion) must not execute concurrently across multiple instances.

**Decision:** Use ShedLock with JDBC provider for distributed lock management.

**Dependencies:**
```kotlin
implementation("net.javacrumbs.shedlock:shedlock-spring")
implementation("net.javacrumbs.shedlock:shedlock-provider-jdbc-template")
```

**Consequences:**
- Lock state stored in the database — no additional infrastructure (Redis/ZooKeeper) required
- Prevents the same Source being fetched and ingested twice across replicas
- Lock duration is configurable per job

---

## ADR-023: Sealed Interfaces for Type-Safe Domain Modeling

**Status:** Adopted (selective)

**Context:** Some domain concepts have a fixed set of variants that should be exhaustively handled at compile time.

**Decision:** Use Java sealed interfaces where the set of implementations is closed and compile-time exhaustiveness is valuable.

**Example implementations:**
```java
sealed interface ClaimCheckResult permits Supported, Unsupported, Gap
sealed interface FetchOutcome permits Unchanged, NewSnapshot, FetchFailed
sealed interface ProcessingResult permits Success, Failure, Retry
```

**Not used for commands** — commands are independent records, not a sealed hierarchy.

**Consequences:**
- Pattern matching with `switch` expressions exhaustively covers all variants
- Compiler error if a new variant is added but not handled
- Used selectively — only where the type set is truly closed
