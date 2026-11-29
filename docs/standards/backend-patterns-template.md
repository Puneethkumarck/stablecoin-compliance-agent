# Backend Patterns, Architecture & Coding Standards Template

> Problem → Solution reference for AI agents and developers implementing the Stablecoin Regulation Compliance Agent backend.
> Agents: consult the relevant section when implementing a specific pattern. Each section is self-contained.
> Code examples use this project's domain terms from [CONTEXT.md](../../CONTEXT.md) (Version, Question, Answer record, Profile, Review log). Some examples are illustrative and not designed features; the patterns, not the example, are the standard.

**Stack:** Java 25, Spring Boot 4.2, Gradle, PostgreSQL + pgvector + full-text (hybrid retrieval), Flyway, Lombok, MapStruct, Spring AI (model connection and vector search only, project [ADR 0007](../adr/0007-own-orchestration-spring-ai-for-plumbing-only.md))
**Architecture:** Two deployables, the ingester and Answering ([ADR 0019](../adr/0019-two-deployables-ingester-and-answering.md)); Hexagonal (Ports & Adapters) + DDD + CQRS. They never call each other: the ingester publishes events to Kafka through a transactional outbox, and Answering consumes them ([ADR 0022](../adr/0022-events-over-kafka-with-version-bundles.md)).

For coding rules see [coding-standards.md](coding-standards.md). For engineering decisions (ADR-0NN) see [engineering-decisions.md](engineering-decisions.md). Project decisions live in [../adr/](../adr/). For the full doc index see [README.md](README.md).

---

## Table of Contents

1. [Project Structure & Module Organization](#1-project-structure--module-organization)
2. [Hexagonal Architecture (Ports & Adapters)](#2-hexagonal-architecture-ports--adapters)
3. [Domain-Driven Design (DDD)](#3-domain-driven-design-ddd)
4. [CQRS — Command Query Responsibility Segregation](#4-cqrs--command-query-responsibility-segregation)
5. [REST API Layer](#5-rest-api-layer)
6. [Error Handling](#6-error-handling)
7. [Validation](#7-validation)
8. [Persistence & Repository Layer](#8-persistence--repository-layer)
9. [Multi-Tenancy](#9-multi-tenancy)
10. [Event-Driven Architecture](#10-event-driven-architecture) — adopted with changes (plain Spring Kafka consumer)
11. [Outbox Pattern](#11-outbox-pattern) — adopted (namastack, ingester only)
12. [Mapping (DTO ↔ Domain)](#12-mapping-dto--domain)
13. [Security](#13-security)
14. [Testing](#14-testing)
15. [Observability (Metrics, Tracing, Logging)](#15-observability-metrics-tracing-logging)
16. [Database Migrations](#16-database-migrations)
17. [Configuration Management](#17-configuration-management)
18. [Infrastructure & Deployment](#18-infrastructure--deployment)
19. [Inter-Service Communication](#19-inter-service-communication) — not adopted
20. [Workflow Orchestration](#20-workflow-orchestration)
21. [Caching](#21-caching)
22. [Feature Flags](#22-feature-flags)
23. [File Naming & Package Conventions](#23-file-naming--package-conventions)

---

## 1. Project Structure & Module Organization

### Problem
A backend grows into a tangled monolith when there is no enforced module boundary. Teams need a structure that makes dependency direction visible and prevents accidental coupling.

### Solution — Gradle Multi-Module with Layered Sub-Modules

Each deployable (`ingester`, `answering`) is a Spring Boot application laid out as below, with `{service-name}` standing for its name. **The authoritative layout is [project-structure.md](project-structure.md)**: in this project there is no `-common` module, and both deployables live in one Gradle build.

```
{service-name}/
├── {service-name}-api/              # Public DTOs, validators (java-library)
├── {service-name}-common/           # Shared value objects, enums, constants within bounded context
├── {service-name}/                  # Main Spring Boot application (core module)
│   └── src/main/java/com/{org}/{domain}/{service}/
│       ├── domain/                  # Core business logic (innermost layer)
│       │   ├── {aggregate}/         # Aggregate + command handlers + domain services
│       │   │   ├── model/
│       │   │   │   ├── core/        # Aggregate root + value objects
│       │   │   │   ├── events/      # Domain events + commands
│       │   │   │   └── query/       # Query parameter objects
│       │   │   ├── {Aggregate}CommandHandler.java
│       │   │   ├── {Aggregate}CreationService.java
│       │   │   └── {Aggregate}Repository.java       # Port interface
│       │   ├── common/              # Shared port interfaces + value objects
│       │   ├── exceptions/          # Domain-specific exceptions
│       │   └── EventPublisher.java  # Generic in-process event publisher port
│       ├── application/             # Input adapters (driving side)
│       │   ├── config/              # WebConfig
│       │   ├── security/            # Roles constants
│       │   ├── controller/          # REST controllers + GlobalExceptionHandler + ErrorCodes
│       │   │   └── {resource}/      # Per-resource: Controller, handler/, mapper/
│       │   └── job/                 # @Scheduled cron jobs
│       ├── infrastructure/          # Output adapters (driven side)
│       │   ├── db/                  # JPA entities, Spring Data repos, adapters
│       │   │   └── {aggregate}/     # Entity, JpaRepository, RepositoryAdapter, mapper/
│       │   ├── client/              # Outbound HTTP (RestClient + package-private adapters)
│       │   │   └── {source}/        # Adapter, RestClient config, response DTOs
│       │   └── common/
│       └── config/                  # Spring configuration classes
│   └── src/main/resources/
│       ├── application.yml
│       ├── application-test.yml     # Test profile (WireMock URLs, fast intervals)
│       ├── application-{profile}.yml
│       └── db/migration/            # Flyway: V{N}__{TICKET}_{description}.sql
│   └── src/test/java/               # Unit tests (Mockito, no Spring context)
│   └── src/testFixtures/java/       # Shared fixtures, stubs, base test classes
│       └── com/{org}/{domain}/{service}/test/
│           ├── FullContextIntegrationTest.java    # Integration test base
│           ├── RestControllerAbstractTest.java    # Controller test base
│           ├── TestUtils.java                     # eqIgnoringTimestamps, eqIgnoring
│           ├── commons/
│           │   └── AuthenticationGenerator.java
│           ├── fixtures/
│           │   ├── {Aggregate}Fixtures.java       # One per aggregate (constants per state)
│           │   └── CommonFixtures.java            # SOME_AS_OF_DATE, SOME_PROFILE, etc.
│           ├── stubs/
│           │   └── {service}/{Service}Stubs.java  # One per external service (WireMock)
│           └── request/
│               └── Invalid{Request}Provider.java  # ArgumentsProvider for validation tests
│   └── src/integration-test/java/   # Integration tests (Spring context, DB, WireMock)
│   └── src/business-test/           # End-to-end business tests (real server)
│       ├── java/
│       │   └── com/{org}/{domain}/{service}/
│       │       ├── BusinessTest.java              # Base: @SpringBootTest(DEFINED_PORT) + @DirtiesContext
│       │       ├── {Feature}FlowBusinessTest.java
│       │       └── common/
│       │           ├── TestContext.java            # Builder-based test state holder
│       │           ├── BusinessTestHelper.java
│       │           └── BusinessTestMapper.java
│       └── resources/
│           └── batch/               # Test data files (CSV, etc.)
├── build.gradle
└── settings.gradle
```

### Module Responsibilities

| Module | Purpose | Gradle Plugin |
|--------|---------|---------------|
| `{service-name}-api` | Public API contracts: DTOs, validation annotations | `java-library` |
| `{service-name}-common` | Shared value objects, enums, constants within bounded context | `java-library` |
| `{service-name}` (core) | Main application: domain, application, infrastructure layers | `org.springframework.boot` |

### Module Dependency Rules

```
{service-name}-api       → (nothing)
{service-name}-common    → (nothing)
{service-name} (core)    → {service-name}-api (implementation)
                         → {service-name}-common (implementation)
```

- `-api` has **no dependency** on the core module
- Core module depends on `-api` and `-common` via `implementation`
- There are no other backend services, so there is no client SDK module and no cross-service dependency

### Source Set Layout (Core Module)

The core module has **five** physically separated source sets:

| Source Set | Directory | Scope | Speed |
|---|---|---|---|
| **Production** | `src/main/java/` | Application code | N/A |
| **Unit** | `src/test/java/` | Single class, mocked deps (Mockito) | Fast |
| **Test Fixtures** | `src/testFixtures/java/` | Shared fixtures, stubs, base test classes | N/A |
| **Integration** | `src/integration-test/java/` | Spring context + DB + WireMock + MockMvc | Medium |
| **Business** | `src/business-test/java/` | Full E2E: real server + WireMock + DB | Slow |

### Build File Pattern — Root `build.gradle`

```gradle
plugins {
    id 'org.springframework.boot' apply false
    id 'io.spring.dependency-management' version '1.1.6' apply false
    id 'java'
}

subprojects {
    group = 'com.{org}.{domain}'

    java {
        toolchain {
            languageVersion = JavaLanguageVersion.of(25)
        }
    }
}
```

### Build File Pattern — Core Module `build.gradle`

```gradle
plugins {
    id 'org.springframework.boot'
    id 'io.spring.dependency-management'
    id 'java-test-fixtures'
}

// Custom source sets for integration and business tests
sourceSets {
    integrationTest {
        compileClasspath += sourceSets.main.output + sourceSets.testFixtures.output
        runtimeClasspath += sourceSets.main.output + sourceSets.testFixtures.output
    }
    businessTest {
        compileClasspath += sourceSets.main.output + sourceSets.testFixtures.output
        runtimeClasspath += sourceSets.main.output + sourceSets.testFixtures.output
    }
}

configurations {
    integrationTestImplementation.extendsFrom testImplementation
    integrationTestRuntimeOnly.extendsFrom testRuntimeOnly
    businessTestImplementation.extendsFrom testImplementation
    businessTestRuntimeOnly.extendsFrom testRuntimeOnly
}

dependencies {
    implementation project(":{service-name}-api")
    implementation project(":{service-name}-common")

    // Spring Boot starters
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
    implementation 'org.springframework.boot:spring-boot-starter-validation'
    implementation 'org.springframework.boot:spring-boot-starter-actuator'
    implementation 'org.springframework.boot:spring-boot-starter-security'

    // AI: model connection + pgvector vector store only (project ADR 0007)
    implementation 'org.springframework.ai:spring-ai-starter-model-anthropic'
    implementation 'org.springframework.ai:spring-ai-starter-vector-store-pgvector'

    // Resilience for outbound RestClient calls (official-source fetching):
    // retries/backoff use Spring Framework 7's built-in @Retryable (no extra dependency).
    // Add Resilience4j only if a circuit breaker is needed; confirm its Boot 4 artifact on Maven Central.

    // Observability
    implementation 'io.micrometer:micrometer-registry-prometheus'

    // MapStruct
    implementation "org.mapstruct:mapstruct:${mapstructVersion}"
    annotationProcessor "org.mapstruct:mapstruct-processor:${mapstructVersion}"

    // Lombok
    compileOnly 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok'

    // Database
    runtimeOnly 'org.postgresql:postgresql'
    implementation 'org.flywaydb:flyway-core'

    // Testing — unit tests
    testImplementation 'org.springframework.boot:spring-boot-starter-test'
    testImplementation 'org.junit.platform:junit-platform-launcher'

    // Test fixtures — shared across unit, integration, and business tests
    testFixturesApi testFixtures(project(":{service-name}-api"))
    testFixturesImplementation 'org.assertj:assertj-core'
    testFixturesImplementation 'org.mockito:mockito-core'

    // Integration test infrastructure
    testImplementation 'org.springframework.boot:spring-boot-testcontainers'
    testImplementation 'org.testcontainers:junit-jupiter'
    testImplementation 'org.testcontainers:postgresql'   // use the pgvector/pgvector image
    testImplementation 'org.wiremock:wiremock-standalone:${wiremockVersion}'
    testImplementation 'com.tngtech.archunit:archunit-junit6:${archunitVersion}'
    testImplementation 'org.springframework.security:spring-security-test'

    developmentOnly 'org.springframework.boot:spring-boot-devtools'
}

test {
    useJUnitPlatform()
}

tasks.register('integrationTest', Test) {
    testClassesDirs = sourceSets.integrationTest.output.classesDirs
    classpath = sourceSets.integrationTest.runtimeClasspath
    useJUnitPlatform()
    shouldRunAfter test
}

tasks.register('businessTest', Test) {
    testClassesDirs = sourceSets.businessTest.output.classesDirs
    classpath = sourceSets.businessTest.runtimeClasspath
    useJUnitPlatform()
    shouldRunAfter tasks.named('integrationTest')
}

check.dependsOn integrationTest
```

### Build File Pattern — API Module `build.gradle`

```gradle
plugins {
    id 'java-library'
}

dependencies {
    implementation 'org.springframework.boot:spring-boot-starter-validation'
    api "com.neovisionaries:nv-i18n:${neovisionariesVersion}"

    testImplementation 'org.springframework.boot:spring-boot-starter-test'
}
```

### Key Rules
- **Dependency direction**: `api → (nothing)`, `infrastructure → domain`, `application → domain`. Domain NEVER depends on infrastructure or application.
- **Test fixtures**: Use `src/testFixtures/` for builders, stubs, and base test classes shared across all test source sets (unit, integration, business).
- **Business tests** make real HTTP calls against the running server with a test-only `RestClient`.
- **Integration tests** use Testcontainers (PostgreSQL with pgvector) + WireMock.

---

## 2. Hexagonal Architecture (Ports & Adapters)

### Problem
Business logic becomes tightly coupled to frameworks (Spring, JPA, Spring AI, HTTP clients), making it untestable in isolation and expensive to change infrastructure.

### Solution — Ports in Domain, Adapters in Infrastructure

```
┌─────────────────────────────────────────────────────┐
│            Application Layer (Adapters)              │
│   REST Controllers, Exception Handlers              │
│   Webhook Handlers, Validators                      │
├─────────────────────────────────────────────────────┤
│                 Domain Layer (Core)                  │
│   Entities, Value Objects, Aggregates               │
│   Command/Query Handlers (@Component)               │
│   Domain Services (@Service)                        │
│   Repository Ports (interfaces)                     │
│   EventPublisher Port (interface)                   │
├─────────────────────────────────────────────────────┤
│             Infrastructure Layer (Adapters)          │
│   JPA Repository Impls, In-process Event Publishers │
│   RestClient Adapters, File Storage, External APIs  │
│   Spring AI Model + Vector Store Adapters           │
└─────────────────────────────────────────────────────┘
```

> **Note on Domain Layer Annotations:** In this codebase, the domain layer is NOT fully framework-free.
> - **Aggregates and Value Objects** (Java records) are pure — only `@Builder(toBuilder = true)` from Lombok.
> - **Domain Services and Command Handlers** (classes) use Spring annotations (`@Component`, `@Service`, `@Transactional`) and Lombok (`@RequiredArgsConstructor`, `@Slf4j`) because they are Spring-managed beans requiring dependency injection.
> - **No JPA annotations** appear in the domain layer — persistence is cleanly separated.

### Port (Domain Layer) — Repository Interface

```java
package com.{org}.{service}.domain;

public interface QuestionRepository {
    Question save(Question question);
    Optional<Question> getByTenantIdAndId(TenantId tenantId, QuestionId id);
    List<Question> saveAll(List<Question> questions);
    List<Question> findAllByStatus(QuestionStatus status);
}
```

### Port (Domain Layer) — Event Publisher Interface

```java
package com.{org}.{service}.domain;

public interface EventPublisher<T> {
    void publish(T event);
}
```

### Adapter (Infrastructure Layer) — JPA Repository Implementation

```java
package com.{org}.{service}.infrastructure;

@Repository
@RequiredArgsConstructor
class ProfileRepositoryAdapter implements ProfileRepository {   // package-private

    private final ProfileJpaRepository jpaRepository;
    private final ProfileEntityMapper mapper;

    @Override
    public void save(Profile profile) {
        var entity = mapper.mapToEntity(profile);
        jpaRepository.save(entity);
    }

    @Override
    public Profile fetchById(TenantId tenantId, ProfileId id) {
        return jpaRepository.findById(new TenantedUuid(tenantId.value(), id.value()))
            .map(mapper::mapToDomain)
            .orElseThrow(() -> new ProfileNotFoundException(id));
    }
}
```

### Adapter (Infrastructure Layer) — Event Publisher (in-process)

```java
package com.{org}.{service}.infrastructure;

@Component
@RequiredArgsConstructor
class QuestionStatusSpringEventPublisher implements EventPublisher<QuestionStatusEvent> {   // package-private

    private final ApplicationEventPublisher applicationEventPublisher;

    @Override
    public void publish(QuestionStatusEvent event) {
        applicationEventPublisher.publishEvent(event);
    }
}
```

Inside one deployable, domain events are delivered with Spring's `ApplicationEventPublisher` (use `@TransactionalEventListener` when a listener must run only after commit). Events that cross to the other deployable go through the outbox to Kafka (section on the outbox below).

### Key Rules
- **Domain aggregates/value objects** (records) are framework-free — no `@Entity`, no `@Component`, only `@Builder(toBuilder = true)` from Lombok.
- **Domain services and command handlers** (classes) ARE Spring-managed beans — they use `@Component`, `@Service`, `@RequiredArgsConstructor`, `@Slf4j`, and `@Transactional`.
- **No JPA annotations** in the domain layer — persistence mapping lives in infrastructure.
- All repository interfaces (ports) are defined in the domain package.
- Infrastructure adapters implement domain interfaces, are annotated with `@Repository` or `@Component`, and are **package-private**.
- Outbound HTTP uses `RestClient` inside a package-private infrastructure adapter behind a domain port (`RestTemplate` is deprecated in Boot 4.2).
- Spring AI types (`ChatModel`, `VectorStore`) appear only in infrastructure adapters; retrieval and verification logic is our own domain code (project ADR 0007).
- Application layer (controllers, validators) depends on domain — never on infrastructure directly.

---

## 3. Domain-Driven Design (DDD)

### Problem
Business concepts are scattered across classes, leading to an anemic domain model where entities are just data bags and all logic lives in service classes.

### Solution — Rich Domain Model with Aggregates, Value Objects, and Domain Events

### 3.1 Entity Base Classes

```java
// Base entity with optimistic locking and timestamps
@MappedSuperclass
public abstract class TimestampedEntity {
    @Version
    private Long version;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;
}

// UUID-based entity
@MappedSuperclass
public abstract class UuidEntity {
    @Id
    private UUID id;
}

// Multi-tenant UUID entity with composite key
@MappedSuperclass
public abstract class TenantedUuidEntity {
    @EmbeddedId
    private TenantedUuid id;
}
```

### 3.2 Composite ID for Multi-Tenancy

```java
@Embeddable
public class TenantedUuid implements Serializable {
    @Column(name = "tenant_id")
    private UUID tenantId;

    @Column(name = "id")
    private UUID id;
}
```

### 3.3 Time-Based Sortable IDs (UUID v7)

```java
public class TimebasedId implements Serializable {
    private UUID id;  // UUID v7

    public Instant getTimestamp() {
        // Extract timestamp from UUID v7
    }
}
```

### 3.4 Value Objects — Immutable Records

```java
// Effective period value object (to is null while the Version is still in force)
@Builder(toBuilder = true)
public record EffectivePeriod(LocalDate from, LocalDate to) {}

// Type-safe ID wrappers
public record QuestionId(UUID value) {}
public record EventId(UUID value) {}
public record InstrumentId(UUID value) {}
public record VersionId(UUID value) {}
public record AnswerRecordId(UUID value) {}

// Generic value wrapper for comparable types
public abstract class ValueWrapper<T extends Comparable<T>> implements Comparable<ValueWrapper<T>> {
    private final T value;

    protected ValueWrapper(T value) {
        this.value = Objects.requireNonNull(value);
    }
}

// Composite value objects
public record ProvisionPath(List<String> segments) {}   // e.g. [Title III, Article 36, 1, (a)]

public record Citation(
    VersionId versionId,
    ProvisionPath provisionPath,
    AuthorityLabel authorityLabel,
    EffectivePeriod effectivePeriod,
    ReviewStatus reviewStatus
) {}
```

### 3.5 Aggregate Root with Business Logic

```java
@Builder(toBuilder = true)
public record Version(
    VersionId id,
    InstrumentId instrumentId,
    GenerationId generationId,
    Fingerprint fingerprint,
    EffectivePeriod effectivePeriod,
    ReviewStatus reviewStatus,
    Instant updatedAt
) implements Comparable<Version> {

    // Compact constructor with null checks
    public Version {
        Objects.requireNonNull(id);
        Objects.requireNonNull(instrumentId);
        Objects.requireNonNull(generationId);
        Objects.requireNonNull(fingerprint);
        Objects.requireNonNull(effectivePeriod);
        Objects.requireNonNull(reviewStatus);
        Objects.requireNonNull(updatedAt);
    }

    // Business logic lives in the aggregate
    public Version rejected(Reviewer reviewer, String reason, Instant at) { ... }

    public boolean isEffectiveOn(LocalDate asOfDate) { ... }

    public void assertNotRejected() {
        if (reviewStatus == ReviewStatus.REJECTED) {
            throw new VersionRejectedException(id);
        }
    }

    public Version reviewed(Reviewer reviewer, Instant at) { ... }
    public Version withEffectivePeriod(EffectivePeriod effectivePeriod) { ... }
    public Version withUpdatedAt(Instant updatedAt) { ... }
    public VersionSummary toSummary() { ... }
    public LegalStatus legalStatusOn(LocalDate asOfDate) { ... }

    @Override
    public int compareTo(Version otherVersion) { ... }   // by effective period start
}
```

### 3.6 Domain Events

```java
// Domain event as a record
public record QuestionStatusEvent(
    UUID questionId,
    QuestionStatus status,
    LocalDate asOfDate,
    String askerReference,
    Instant occurredAt
) {}

public record VersionLoadStatusEvent(
    UUID versionId,
    Status status,
    VersionSummary summary,
    String failureReason
) {
    public enum Status { ACCEPTED, LOADED, FAILED }
}
```

### 3.7 Enums with Business Semantics

```java
public enum AuthorityLabel {
    LAW, BINDING_RULE, GUIDANCE, DRAFT
}

public enum ReviewStatus {
    NOT_YET_REVIEWED, REVIEWED, REJECTED
}

public enum LegalStatus {
    NOT_YET_EFFECTIVE, EFFECTIVE, NO_LONGER_EFFECTIVE
}
```

### Key Rules
- **Aggregates are records** — immutable by default, use `with*()` methods that return new instances.
- **Value objects are records** — no setters, equality by value.
- **IDs are type-safe** — wrap `UUID` in a domain-specific record (`VersionId`, `QuestionId`).
- **Business logic lives in the aggregate** — not in service classes. Services orchestrate, aggregates enforce invariants.
- **Domain events are records** — immutable, timestamped, published via `EventPublisher` port.
- **Annotation split in the domain layer:**
  - **Records** (aggregates, VOs, commands, events): Only `@Builder(toBuilder = true)` from Lombok — framework-free. State transitions return new instances (`toBuilder()` or `with*()`); nothing mutates in place.
  - **Classes** (domain services, command handlers): `@Component`/`@Service`, `@RequiredArgsConstructor`, `@Slf4j` — Spring-managed.
  - **No JPA** (`@Entity`, `@Table`, `@Column`) ever appears in the domain layer.

---

## 4. CQRS — Command Query Responsibility Segregation

### Problem
Read and write models have different performance, scaling, and data shape requirements. Mixing them in a single service creates contention and complexity.

### Solution — Separate Command Handlers and Query Services

### 4.1 Command Objects

> Commands are independent records, NOT a sealed hierarchy.

```java
// Command record with validation
@Builder(toBuilder = true)
public record CreateAnswerRecordCommand(
    AnswerRecordId id,
    TenantId tenantId,
    QuestionId questionId,
    String askerReference,
    LocalDate asOfDate,
    List<Assumption> assumptions,
    List<Citation> citations,
    Map<ModelRole, String> modelVersions
) {
    // Compact constructor validates the record content
    public CreateAnswerRecordCommand {
        if (modelVersions.isEmpty()) {
            throw new InvalidAnswerRecordException("An Answer record must name the model for each role");
        }
    }
}

// Review status change command
@Builder(toBuilder = true)
public record ReviewStatusChangeCommand(
    VersionId versionId,
    @NonNull ReviewStatus status,
    @NonNull String comment,
    String reviewer
) {}
```

### 4.2 Command Handler Interface (Domain Layer)

```java
public interface ReviewCommandHandler<T extends ReviewCommand, R> {
    CommandType getCommandType();
    R handle(T command);
}
```

### 4.3 Concrete Command Handler (Domain Layer)

> **Note:** Command handlers live in the **domain layer**, not the application layer.
> They are co-located with their aggregates (e.g., `domain.review`, `domain.version`).

```java
package {service.package}.domain.review;

@Component
@RequiredArgsConstructor
public class RejectVersionCommandHandler
    implements ReviewCommandHandler<RejectVersionCommand, ReviewLogEntry> {

    private final VersionRepository versionRepository;
    private final ReviewLogRepository reviewLogRepository;

    @Override
    @Transactional
    public ReviewLogEntry handle(RejectVersionCommand command) {
        var version = versionRepository.getAndLock(command.versionId());
        version.assertNotRejected();

        var rejected = version.rejected(command.reviewer(), command.reason(), command.at());   // returns a new record
        versionRepository.save(rejected);

        var entry = ReviewLogEntry.rejection(command);
        return reviewLogRepository.save(entry);
    }

    @Override
    public CommandType getCommandType() {
        return CommandType.REJECT_VERSION;
    }
}
```

### 4.4 Command Routing — List-Based Processor Pattern

> The codebase does NOT use a `Map<CommandType, Handler>` router. Instead it uses
> polymorphic processor lists where each processor decides if it handles the change.

```java
// ReviewChangeProcessor interface
public interface ReviewChangeProcessor {
    void process(ReviewChange reviewChange);
    boolean shouldProcess(ReviewChange reviewChange);
}

// Abstract base processor
public abstract class ReviewStatusChangeProcessor implements ReviewChangeProcessor {
    // Common logic; subclasses implement shouldProcess()
}

// Concrete processor
@Component
public class ReviewStatusChangeToRejectedProcessor extends ReviewStatusChangeProcessor {
    @Override
    public boolean shouldProcess(ReviewChange change) {
        return change.newStatus() == ReviewStatus.REJECTED;
    }
}

// Event handler routes via list iteration
@Component
@RequiredArgsConstructor
public class ReviewEventHandler {
    private final List<ReviewChangeProcessor> reviewChangeProcessors;

    private void processReviewChange(ReviewChange reviewChange) {
        reviewChangeProcessors.forEach(processor -> processor.process(reviewChange));
    }
}
```

### 4.5 Query Service (Read Side)

```java
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AnswerRecordSearchService {

    private final AnswerRecordReadOnlyRepository answerRecordRepository;

    public Page<AnswerRecordView> search(TenantId tenantId, AnswerRecordFilter filter, Pageable pageable) {
        return answerRecordRepository.findByFilter(tenantId, filter, pageable);
    }

    public Optional<AnswerRecordView> getById(AnswerRecordId id, TenantId tenantId) {
        return answerRecordRepository.findByIdAndTenantId(id, tenantId);
    }
}
```

### Key Rules
- **Command handlers live in the domain layer** — co-located with their aggregates (e.g., `domain.review.RejectVersionCommandHandler`).
- **Commands are independent records** — not a sealed hierarchy. Each command is a standalone `@Builder(toBuilder = true)` record.
- **Commands mutate state** — handled by `*CommandHandler` classes within a transaction.
- **Queries read state** — handled by `*SearchService` or `*QueryService` with `readOnly = true`.
- **Command routing** — list-based polymorphic routing. Spring auto-collects all `@Component` processors implementing a common interface. Each processor decides via `shouldProcess()` whether it handles the change.
- **Sealed types exist elsewhere** — `sealed interface ClaimCheckVerdict`, `sealed interface FetchOutcome` (for domain-specific type hierarchies), not on commands.
- **`@Transactional` goes directly on the handler method** — no TransactionalProxy wrapper.
- **Handler annotations** — `@Component @RequiredArgsConstructor` (Spring-managed beans in the domain layer).

---

## 5. REST API Layer

### Problem
Inconsistent API design across endpoints leads to poor developer experience, undiscoverable endpoints, and fragile integrations.

### Solution — Consistent Controller Patterns

> Controller examples below show the structural pattern used for all controllers.

### 5.1 Controller Structure

```java
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
public class VersionReviewController {

    private final ReviewStatusChangeCommandHandler commandHandler;
    private final VersionQueryService queryService;
    private final VersionResponseMapper responseMapper;

    @PostMapping("/versions/commands")
    public ResponseEntity<ReviewCommandResponse> executeCommand(
            @RequestBody @Valid ReviewCommandRequest request) {
        var command = responseMapper.toDomain(request);
        var result = commandHandler.handle(command);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(responseMapper.toApi(result));
    }

    @GetMapping("/versions/{versionId}")
    public ResponseEntity<VersionResponse> getVersion(
            @PathVariable @UuidValidation String versionId) {
        var version = queryService.getVersion(versionId);
        return ResponseEntity.ok(responseMapper.toApi(version));
    }

    @GetMapping("/versions")
    public ResponseEntity<Page<VersionResponse>> listVersions(
            Pageable pageable,
            @RequestParam(name = "instrument-id", required = false) UUID instrumentId,
            @RequestParam(name = "review-status", required = false) ReviewStatus reviewStatus) {
        var versions = queryService.listVersions(instrumentId, reviewStatus, pageable);
        return ResponseEntity.ok(versions.map(responseMapper::toApi));
    }
}
```

### 5.2 API Versioning — Path-Based

```java
// Public API — versioned
@RequestMapping("/api/v1")

// Admin API — separate prefix
@RequestMapping("/api/v1/admin")

// Configurable base path (for shared libraries)
@RequestMapping("${openapi.service.base-path:/service}/v1")
```

### 5.3 Request/Response DTOs — Java Records

```java
// Request DTO with validation
public record CreateQuestionRequest(
    @NotBlank String text,
    @NotNull LocalDate asOfDate,
    @NotNull @Valid AssumptionsRequest assumptions,
    UUID profileId
) {}

// Response DTO
public record VersionResponse(
    UUID id,
    UUID instrumentId,
    String fingerprint,
    LocalDate effectiveFrom,
    LocalDate effectiveTo,
    String reviewStatus,
    Instant createdAt,
    Instant updatedAt
) {}

// Batch request with size validation
public record BatchQuestionRequest(
    @NotNull @Size(min = 1, max = 100) List<@Valid CreateQuestionRequest> questions
) {}
```

### 5.4 Pagination

```java
// Spring Data Pageable — pass directly from controller
@GetMapping("/answer-records")
public ResponseEntity<Page<AnswerRecordResponse>> getAnswerRecords(
        @Valid AnswerRecordFilter filter,
        @AuthenticationPrincipal AuthenticatedUser user,
        Pageable pageable) {
    return ResponseEntity.ok(service.search(user.tenantId(), filter, pageable));
}

// Custom pagination wrapper (when Spring Page is not suitable)
public class AdminPageableDto<T> {
    private List<T> items;
    private int pageNumber;
    private int totalPages;
    private long totalElements;
}
```

### 5.5 ResponseEntity Patterns

```java
// 200 OK — standard response
return ResponseEntity.ok(data);

// 200 OK — with cache control
CacheControl CACHE_CONTROL = CacheControl.maxAge(Duration.ofHours(1))
    .cachePrivate()
    .staleWhileRevalidate(Duration.ofMinutes(5));
return ResponseEntity.ok().cacheControl(CACHE_CONTROL).body(data);

// 201 Created
return ResponseEntity.status(HttpStatus.CREATED).body(created);

// 202 Accepted — async operations
return ResponseEntity.accepted().build();

// 204 No Content — successful delete/update with no body
return ResponseEntity.noContent().build();

// 404 Not Found
return ResponseEntity.notFound().build();
```

### 5.6 Security on Endpoints

```java
@Secured({"ROLE_ADMIN", "ROLE_MEMBER"})
@GetMapping("/answer-records")
public ResponseEntity<List<AnswerRecordResponse>> getAnswerRecords(
        @AuthenticationPrincipal AuthenticatedUser user) {
    return ResponseEntity.ok(service.getAnswerRecords(user.tenantId()));
}

// Role constants
@Secured({ROLE_ADMIN})
@PostMapping("/admin/settings")
public ResponseEntity<Void> updateSetting(@RequestBody @Valid SettingRequest request) { ... }
```

### Key Rules
- **Path-based versioning**: `/api/v1/...`. Admin endpoints under `/api/v1/admin/...`.
- **DTOs are records**: Immutable, with Jakarta Validation annotations.
- **Controllers are thin**: Delegate to command processor or query service immediately.
- **Annotations**: `@Slf4j @RestController @RequiredArgsConstructor @RequestMapping("/api/v1")`. No class-level `@Validated`: Spring MVC validates bodies and parameters itself (§7.1).
- **No business logic in controllers** — only mapping and delegation.

---

## 6. Error Handling

### Problem
Each endpoint handles errors differently, returning inconsistent error shapes. Callers can't reliably parse error responses.

### Solution — One `GlobalExceptionHandler` in Answering, One `ApiError` Shape

The ingester serves no API ([ADR 0019](../adr/0019-two-deployables-ingester-and-answering.md)), so only Answering has a handler. The rules are in [coding-standards.md](coding-standards.md) §2.6, §3.2 and §7.4. This section shows them together.

### 6.1 Standard Error Response

`ApiError` is part of Answering's public contract, so it lives in `answering-api` (`dev.stablecoin.agent.answering.api.model.common`). It is a plain record, free of Spring and Jackson:

```java
@Builder
public record ApiError(
    String code,       // SCA-ANS-NNNN
    String status,     // HTTP status reason phrase ("Bad Request", "Not Found")
    String message,    // Human-readable; only the reason phrase for 5XX and framework errors
    Detail details     // Field errors; null when there are none
) {
    @Builder
    public record Detail(
        String documentLink,
        Map<String, List<String>> errors   // field path or request parameter name -> messages
    ) {}
}
```

Jackson reads and writes records through their canonical constructor, so no `@Jacksonized` is needed, and the contract module stays free of Jackson.

### 6.2 Global Exception Handler

```java
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String INVALID_REQUEST_CONTENT = "Invalid request content";

    // @Valid on a request body, when no other parameter of the method has a constraint.
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationError(fieldErrors(ex.getBindingResult(), new LinkedHashMap<>()), headers);
    }

    // Built-in method validation: a constraint on any parameter (or on the return value).
    // Errors of a @Valid body in the same method arrive here too, not in handleMethodArgumentNotValid.
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (ex.isForReturnValue()) {
            return handleExceptionInternal(ex, null, headers, INTERNAL_SERVER_ERROR, request); // our bug: 500, logged
        }
        var errors = new LinkedHashMap<String, List<String>>();
        for (var result : ex.getParameterValidationResults()) {
            if (result instanceof ParameterErrors bodyErrors) {
                fieldErrors(bodyErrors, errors); // a @Valid object: keyed by field path
            } else {
                result.getResolvableErrors().forEach(error -> errors
                        .computeIfAbsent(requestName(result.getMethodParameter()), key -> new ArrayList<>())
                        .add(error.getDefaultMessage())); // a path, query or header value: keyed by its request name
            }
        }
        // No cross-parameter constraints are used yet; map getCrossParameterValidationResults() with the first one.
        return validationError(errors, headers);
    }

    // Every other exception Spring MVC raises (404, 405, 415, unreadable body, missing path variable...):
    // keep its status, answer with the reason phrase only.
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (request instanceof ServletWebRequest servletRequest
                && servletRequest.getResponse() != null
                && servletRequest.getResponse().isCommitted()) {
            return null; // same as the base class: nothing can be written any more
        }
        var status = Optional.ofNullable(HttpStatus.resolve(statusCode.value())).orElse(INTERNAL_SERVER_ERROR);
        if (status.is5xxServerError()) {
            request.setAttribute(WebUtils.ERROR_EXCEPTION_ATTRIBUTE, ex, WebRequest.SCOPE_REQUEST); // as the base class does
            log.error("Request failed: ", ex);
        }
        var code = status.is5xxServerError() ? INTERNAL_ERROR_CODE : status == NOT_FOUND ? NOT_FOUND_CODE : BAD_REQUEST_CODE;
        return ResponseEntity.status(status).headers(headers).body(toError(status.getReasonPhrase(), code, status, null));
    }

    // Domain exceptions: one @ExceptionHandler per exception type, each with one status and one code.
    // Added by the epic that introduces the exception, for example:
    //
    // @ExceptionHandler(QuestionNotFoundException.class)
    // ResponseEntity<Object> handleNotFound(QuestionNotFoundException ex) {
    //     return ResponseEntity.status(NOT_FOUND).body(toError(ex.getMessage(), NOT_FOUND_CODE, NOT_FOUND, null));
    // }

    // Security (E5): map AccessDeniedException to 403 and AuthenticationException to 401 here before any endpoint
    // relies on method security (@RolesAllowed). Until then the catch-all below would answer them with 500.

    // Anything unmapped, including a domain exception with no mapping yet: a sanitized 500.
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnmapped(Exception ex) {
        log.error("Unmapped exception: ", ex);
        return ResponseEntity.status(INTERNAL_SERVER_ERROR)
                .body(toError(INTERNAL_SERVER_ERROR.getReasonPhrase(), INTERNAL_ERROR_CODE, INTERNAL_SERVER_ERROR, null));
    }

    private ResponseEntity<Object> validationError(Map<String, List<String>> errors, HttpHeaders headers) {
        return ResponseEntity.status(BAD_REQUEST)
                .headers(headers)
                .body(toError(INVALID_REQUEST_CONTENT, BAD_REQUEST_CODE, BAD_REQUEST, errors));
    }

    private static Map<String, List<String>> fieldErrors(Errors source, Map<String, List<String>> errors) {
        source.getFieldErrors().forEach(error -> errors
                .computeIfAbsent(error.getField(), key -> new ArrayList<>())
                .add(error.getDefaultMessage()));
        source.getGlobalErrors().forEach(error -> errors
                .computeIfAbsent(error.getObjectName(), key -> new ArrayList<>())
                .add(error.getDefaultMessage()));
        return errors;
    }

    // The name the client used: the @PathVariable, @RequestParam or @RequestHeader name (MergedAnnotation resolves
    // the value/name alias), else the Java parameter name, which -parameters provides.
    private static String requestName(MethodParameter parameter) {
        var annotations = MergedAnnotations.from(parameter.getParameterAnnotations());
        return Stream.of(PathVariable.class, RequestParam.class, RequestHeader.class)
                .map(annotations::get)
                .filter(MergedAnnotation::isPresent)
                .map(annotation -> annotation.getString("name"))
                .filter(name -> !name.isEmpty())
                .findFirst()
                .orElse(parameter.getParameterName());
    }

    private static ApiError toError(String message, String code, HttpStatus status, Map<String, List<String>> errors) {
        return ApiError.builder()
                .code(code)
                .status(status.getReasonPhrase())
                .message(status.is5xxServerError() ? status.getReasonPhrase() : message)
                .details(errors == null || errors.isEmpty() ? null : ApiError.Detail.builder().errors(errors).build())
                .build();
    }
}
```

### 6.3 Domain Exceptions

Domain exceptions are plain `RuntimeException` subclasses with a contextual message. They carry no error code and no HTTP status. The domain cannot import `org.springframework.http`, and the architecture tests fail if it does (testing-standards §10). `GlobalExceptionHandler` maps each type.

```java
public class VersionNotFoundException extends RuntimeException {
    public VersionNotFoundException(VersionId versionId) {
        super("Could not find version with id: %s".formatted(versionId));
    }
}
```

Where a caller must decide whether to retry (for example, an outbound fetch in the ingester), mark the exception with a plain domain interface, not an error code:

```java
public interface NonRetryableException {}   // domain/exceptions/

public class SourceDocumentGoneException extends RuntimeException implements NonRetryableException {
    public SourceDocumentGoneException(String url) {
        super("The official source no longer serves %s".formatted(url));
    }
}
```

**Error codes:** one `ErrorCodes` class per deployable, `SCA-{AREA}-{NNNN}` with the area `ING` or `ANS` and numbers 1–9999 (coding-standards §2.6). Answering's sits beside `GlobalExceptionHandler`; the ingester's sits in `domain/exceptions/`.

### Key Rules
- **One `GlobalExceptionHandler`, in Answering only**, extending `ResponseEntityExceptionHandler` so Spring MVC's own exceptions keep their status.
- **`ApiError` is the only error shape**, and it lives in `answering-api`.
- **Each domain exception type maps to exactly one status and one code** in the handler. Exceptions carry neither.
- **Framework errors and every 5XX answer with the reason phrase only.** Never expose exception messages or stack traces for them.
- **Log every 5XX at `error` with its exception.** Client errors (4XX) are not logged as errors.

---

## 7. Validation

### Problem
Validation logic is duplicated between controllers, services, and domain. Invalid data reaches the database or causes cryptic errors deep in the stack.

### Solution — Layered Validation Strategy

### 7.1 API Layer — Spring MVC Built-in Validation

Spring MVC validates controller methods itself. Don't put `@Validated` on the controller class. That applies validation through an AOP proxy instead, which throws `ConstraintViolationException` and bypasses the `ApiError` mapping (coding-standards §3.1).

```java
@RestController   // no class-level @Validated
public class VersionController {

    // Body: @Valid, with the constraints on the request record in the -api module
    @PostMapping("/questions")
    public QuestionResponse create(@Valid @RequestBody CreateQuestionRequest request) { ... }

    // Path, query and header values: constraints directly on the parameter
    @GetMapping("/versions/{versionId}")
    public VersionDetailsResponse getVersionDetails(@PathVariable @UuidValidation String versionId) { ... }

    // Collections: constraints on the parameter and on its elements
    @PostMapping("/version-queries")
    public List<VersionResponse> getVersions(
            @RequestBody @Size(min = 1, max = 1000) List<@Valid VersionId> versionIds) { ... }
}

// On request DTOs (-api module)
public record CreateQuestionRequest(
    @NotBlank @Size(max = 4000) String text,
    @NotNull LocalDate asOfDate,
    @NotNull @Valid AssumptionsRequest assumptions,
    UUID profileId
) {}
```

| The controller method has | A failure raises | Response (coding-standards §3.2) |
|---|---|---|
| only `@Valid` on a body | `MethodArgumentNotValidException` | 400 `SCA-ANS-0001`, details keyed by field path |
| a constraint on any parameter, including `@NotNull` next to `@Valid` on a body | `HandlerMethodValidationException`, which also carries the body's errors | 400 `SCA-ANS-0001`, details keyed by field path or request name |
| a failed constraint on its return value | `HandlerMethodValidationException` (`isForReturnValue()`) | 500 `SCA-ANS-0050` |

### 7.2 Ordered Validation Groups

```java
// Define validation groups
public interface FirstValidation {}
public interface SecondValidation {}

@GroupSequence({FirstValidation.class, SecondValidation.class})
public interface OrderedValidationGroup {}

// Use on controller
@PostMapping("/versions/commands")
public ResponseEntity<?> executeCommand(
    @RequestBody @Validated(OrderedValidationGroup.class) ReviewCommandRequest request) { ... }
```

### 7.3 Domain Layer — Invariant Enforcement

```java
public record EffectivePeriod(LocalDate from, LocalDate to) {

    // Constructor validation via compact constructor
    public EffectivePeriod {
        Objects.requireNonNull(from, "from must not be null");
        Preconditions.checkArgument(to == null || !to.isBefore(from),
            "an effective period must not end before it starts");
    }
}

public record Version(VersionId id, ..., ReviewStatus reviewStatus) {

    // Business rule validation in methods
    public void assertNotRejected() {
        if (reviewStatus == ReviewStatus.REJECTED) {
            throw new VersionRejectedException(id);
        }
    }
}
```

### 7.4 Custom Validator Annotation

```java
@Target({FIELD, PARAMETER, TYPE_USE})
@Retention(RUNTIME)
@Constraint(validatedBy = UuidValidator.class)
public @interface UuidValidation {
    String message() default "Invalid UUID format";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}

public class UuidValidator implements ConstraintValidator<UuidValidation, String> {
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) return true; // @NotNull handles nulls
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
```

### Key Rules
- **API layer**: Jakarta Bean Validation (`@NotNull`, `@NotBlank`, `@Valid`, `@Size`).
- **Domain layer**: `Objects.requireNonNull()` in constructors, `assert*()` methods for business rules.
- **Never validate in infrastructure** — that's too late.
- **No `@Validated` on the controller class.** Spring MVC's built-in validation covers bodies (`@Valid`) and parameters (constraints on the parameter). A class-level `@Validated` switches to an AOP proxy whose `ConstraintViolationException` bypasses the error format.

---

## 8. Persistence & Repository Layer

### Problem
Repository logic leaks into services. Direct JPA usage in application layer creates tight coupling to the ORM.

### Solution — Domain Repository Port + Infrastructure JPA Adapter

### 8.1 Domain Repository Port (Interface)

```java
// Read-only repository (separated for CQRS)
public interface VersionReadOnlyRepository {
    Optional<Version> findById(VersionId id);
    Optional<Version> findByInstrumentIdAndFingerprint(InstrumentId instrumentId, Fingerprint fingerprint);
    Page<Version> findByFilter(VersionFilter filter, Pageable pageable);
}

// Full repository extends read-only
public interface VersionRepository extends VersionReadOnlyRepository {
    Version save(Version version);
    List<Version> saveAll(List<Version> versions);
    Version getAndLock(VersionId id);
}
```

### 8.2 JPA Entity (Infrastructure Layer)

```java
@Entity
@Table(name = "version")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@ToString(onlyExplicitlyIncluded = true)
public class VersionEntity {

    // Library data: no tenant column; keyed by Generation + Version identity (project ADR 0020)
    @EmbeddedId
    @ToString.Include
    private GenerationScopedId id;

    @Column(name = "instrument_id", nullable = false, updatable = false)
    private UUID instrumentId;

    @Column(name = "fingerprint", nullable = false, updatable = false)
    private String fingerprint;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "review_status", nullable = false)
    @Enumerated(EnumType.STRING)
    private ReviewStatus reviewStatus;

    @Version
    private Long version;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;
}
```

### 8.3 Spring Data JPA Repository (Infrastructure)

```java
public interface VersionJpaRepository extends JpaRepository<VersionEntity, GenerationScopedId> {

    Optional<VersionEntity> findByInstrumentIdAndFingerprint(UUID instrumentId, String fingerprint);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM VersionEntity v WHERE v.id = :id")
    Optional<VersionEntity> findByIdForUpdate(@Param("id") GenerationScopedId id);
}
```

### 8.4 Repository Adapter (Bridges Domain ↔ JPA)

```java
@Repository
@RequiredArgsConstructor
class VersionRepositoryAdapter implements VersionRepository {   // package-private

    private final VersionJpaRepository jpaRepository;
    private final VersionEntityMapper mapper;
    private final ActiveGeneration activeGeneration;

    @Override
    public Version save(Version version) {
        var entity = mapper.mapToEntity(version);
        var saved = jpaRepository.save(entity);
        return mapper.mapToDomain(saved);
    }

    @Override
    public Version getAndLock(VersionId id) {
        return jpaRepository.findByIdForUpdate(new GenerationScopedId(activeGeneration.id(), id.value()))
            .map(mapper::mapToDomain)
            .orElseThrow(() -> new VersionNotFoundException(id));
    }

    @Override
    public Optional<Version> findById(VersionId id) {
        return jpaRepository.findById(new GenerationScopedId(activeGeneration.id(), id.value()))
            .map(mapper::mapToDomain);
    }
}
```

### 8.5 Optimistic Locking

```java
// @Version on entity handles optimistic locking
@Version
private Long version;

// Spring Data JPA automatically throws OptimisticLockingFailureException on version mismatch
```

### 8.6 Pessimistic Locking (for concurrent review actions)

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT v FROM VersionEntity v WHERE v.id IN :ids")
List<VersionEntity> findAllByIdForUpdate(@Param("ids") List<GenerationScopedId> ids);
```

### Key Rules
- **Three-layer repo pattern**: Domain port → JPA interface → Adapter.
- **Read/write separation**: `*ReadOnlyRepository` for queries, full `*Repository` extends it.
- **JPA entities live in `infrastructure`** — domain model is separate (records/POJOs).
- **Mapper converts between JPA entity and domain record**.
- **Optimistic locking** via `@Version` for general use.
- **Pessimistic locking** via `@Lock(PESSIMISTIC_WRITE)` where two Reviewers could act on the same Version at once.
- **`open-in-view: false`** — always disable to avoid lazy loading issues.

---

## 9. Multi-Tenancy

### Problem
Multiple organizations share the same deployment. Their data must be strictly isolated, and every query on user data must be scoped to the calling tenant.

### Solution — Tenant ID as First-Class Domain Concept (shared schema + `tenant_id`)

> **Project rule (project [ADR 0010](../adr/0010-shared-library-tenant-scoped-user-data.md)):** The regulation Library (Instruments, versions, Provisions, Passages) is shared by all tenants and carries **no** tenant column. Questions, Answer records and Profiles are tenant-scoped from day one, even while stage 1 has a single tenant. The patterns below apply to tenant-scoped user data only; Library tables use plain `UuidEntity` keys.

### 9.1 TenantId Value Object

```java
public record TenantId(UUID value) {
    public TenantId {
        Objects.requireNonNull(value, "tenantId must not be null");
    }
}
```

### 9.2 Composite Primary Key

```java
@Embeddable
public class TenantedUuid implements Serializable {
    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "id", nullable = false)
    private UUID id;
}
```

### 9.3 Tenanted Base Entity

```java
@MappedSuperclass
public abstract class TenantedUuidEntity {
    @EmbeddedId
    private TenantedUuid id;
}

// Combines tenant isolation with timestamps
@MappedSuperclass
public abstract class TimestampedTenantedUuidEntity extends TenantedUuidEntity {
    @Version
    private Long version;
    private Instant createdAt;
    private Instant updatedAt;
}
```

### 9.4 Tenanted Base ID for Extensions

```java
@MappedSuperclass
public abstract class TenantedId implements Serializable {
    @Column(name = "tenant_id")
    private UUID tenantId;
}

// Service-specific IDs extend it
public class ProfileId extends TenantedId {
    @Column(name = "profile_id")
    private UUID profileId;
}
```

### 9.5 Every Query Scoped by Tenant

```java
// Domain repository — tenantId is ALWAYS a parameter
public interface ProfileRepository {
    Optional<Profile> getByTenantIdAndId(TenantId tenantId, ProfileId id);
    List<Profile> getAndLockProfiles(TenantId tenantId, List<ProfileId> ids);
}

// Application service — extract tenantId from authenticated user
@Service
@RequiredArgsConstructor
public class ProfileService {
    private final ProfileRepository profileRepository;

    public Profile getProfile(TenantId tenantId, ProfileId id) {
        return profileRepository.getByTenantIdAndId(tenantId, id)
            .orElseThrow(() -> new ProfileNotFoundException(id));
    }
}
```

### Key Rules
- **TenantId is a composite key component** — embedded in the primary key of every tenant-scoped table (Questions, Answer records, Profiles).
- **Library tables have no tenant column** — the law is the same for every tenant; never add `tenant_id` to Instruments, versions, Provisions or Passages.
- **Every repository method on tenant-scoped data takes `TenantId`** — no such query ever crosses tenant boundaries.
- **TenantId extracted from `AuthenticatedUser`** at the controller layer, passed down.
- **Database**: one shared schema with a `tenant_id` column on tenant-scoped tables. No schema-per-tenant or database-per-tenant.

---

## 10. Event-Driven Architecture

Adopted with changes: Answering consumes the ingester's events with plain Spring Kafka (`@KafkaListener`, `ErrorHandlingDeserializer`, retries without limit, and dead-lettering to `{topic}.dlt` only for records that can't be read as an event). Spring Cloud Stream is not used. See the [system design](../design/system-design.md) §3 and the [ArcPay outbox reference](../reference/arcpay-events-outbox-kb.md).

---

## 11. Outbox Pattern

Adopted: the ingester publishes every event through the namastack transactional outbox, in the same transaction as the state change it describes. See the [system design](../design/system-design.md) §3 and the [ArcPay outbox reference](../reference/arcpay-events-outbox-kb.md) for the publisher, handler, table and configuration patterns.

---

## 12. Mapping (DTO ↔ Domain)

### Problem
Manual conversion between API DTOs, domain objects, and JPA entities is error-prone and verbose.

### Solution — MapStruct with Spring Component Model

### 12.1 MapStruct Mapper Interface

```java
@Mapper(componentModel = ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ProfileEntityMapper {

    ProfileEntity mapToEntity(Profile domain);

    Profile mapToDomain(ProfileEntity entity);
}
```

### 12.2 Mapper Composition

```java
@Mapper(componentModel = ComponentModel.SPRING, uses = {CitationMapper.class, DateTimeMapper.class})
public interface AnswerResponseMapper {

    AnswerResponse toApi(Answer answer);

    @Mapping(target = "citations", source = "lawSection.citations")
    AnswerDetailResponse toDetailApi(Answer answer);
}
```

### 12.3 Page Mapping

```java
@Mapper(componentModel = ComponentModel.SPRING)
public interface AnswerRecordResponseMapper {

    AnswerRecordResponse toApi(AnswerRecord answerRecord);

    default Page<AnswerRecordResponse> toApi(Page<AnswerRecord> answerRecords) {
        return answerRecords.map(this::toApi);
    }
}
```

### 12.4 Custom Date/Time Mapper

```java
@Mapper(componentModel = ComponentModel.SPRING)
public interface DateTimeMapper {

    default Instant toInstant(OffsetDateTime offsetDateTime) {
        return offsetDateTime != null ? offsetDateTime.toInstant() : null;
    }

    default OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
```

### Key Rules
- **MapStruct** for all DTO ↔ domain ↔ entity mapping.
- **`componentModel = ComponentModel.SPRING`** — mappers are Spring beans, injectable.
- **`unmappedTargetPolicy = ReportingPolicy.IGNORE`** — suppress warnings for unmapped fields.
- **`uses = {...}`** — compose mappers for nested objects and custom types.
- **Page mapping** via `default` method on the mapper interface.

---

## 13. Security

### Problem
Endpoints need consistent authentication, authorization, and role-based access control without duplicating security logic.

### Solution — Spring Security + Central Configuration

### 13.1 Security Annotations on Controllers

```java
@Secured({"ROLE_MEMBER", "ROLE_ADMIN"})
@GetMapping("/answer-records")
public ResponseEntity<List<AnswerRecordResponse>> getAnswerRecords(
    @AuthenticationPrincipal AuthenticatedUser user) { ... }

@Secured({ROLE_ADMIN})
@PostMapping("/admin/settings")
public ResponseEntity<Void> updateSetting(...) { ... }
```

### 13.2 AuthenticatedUser Principal

```java
// Extract from JWT/session
public record AuthenticatedUser(
    String userId,
    Set<String> authorities,   // ROLE_MEMBER, ROLE_ADMIN, ROLE_REVIEWER
    TenantId tenantId
) {}
```

### 13.3 Auditable Annotation

```java
@Auditable  // Custom annotation — triggers audit trail logging for sensitive operations
@PostMapping("/versions/{id}/reject")
public ResponseEntity<Void> rejectVersion(@PathVariable UUID id, @RequestBody @Valid RejectVersionRequest request) { ... }
```

### Key Rules
- **`@Secured` on every endpoint** — explicit role requirements.
- **`@AuthenticationPrincipal`** to inject the authenticated user.
- **TenantId from the principal** — never from request path for data queries.
- **Test security config** — use `spring-security-test` for integration tests (`@WithMockUser`, `SecurityMockMvcRequestPostProcessors`).

---

## 14. Testing

### Problem
Code lacks test confidence. Unit tests mock everything (false confidence), integration tests are flaky and slow, and test data setup is duplicated.

### Solution — Layered Test Strategy with Shared Fixtures

### 14.1 Test Pyramid

```
            ┌─────────────┐
            │  E2E Tests   │  (Few — contract/smoke)
           ┌┴─────────────┴┐
           │ Integration    │  (Moderate — DB, HTTP)
          ┌┴───────────────┴┐
          │   Unit Tests     │  (Many — domain, services, mappers)
          └──────────────────┘
```

### 14.2 Unit Test Pattern — Given-When-Then with Mockito

```java
@ExtendWith(MockitoExtension.class)
class RejectVersionCommandHandlerTest {

    @Mock
    private VersionRepository versionRepository;

    @Mock
    private ReviewLogRepository reviewLogRepository;

    @InjectMocks
    private RejectVersionCommandHandler handler;

    @Test
    void shouldRejectUnreviewedVersion() {
        // given
        var version = new VersionBuilder().withReviewStatus(NOT_YET_REVIEWED).build();
        var command = aRejectVersionCommand().versionId(version.id()).build();
        given(versionRepository.getAndLock(version.id())).willReturn(version);
        var expectedVersion = version.rejected(command.reviewer(), command.reason(), command.at());
        var expectedEntry = ReviewLogEntry.rejection(command);

        // when
        handler.handle(command);

        // then
        then(versionRepository).should().save(eqIgnoringTimestamps(expectedVersion));
        then(reviewLogRepository).should().save(eqIgnoring(expectedEntry, "id"));
    }

    @Test
    void shouldThrowIfVersionAlreadyRejected() {
        // given
        var version = new VersionBuilder().withReviewStatus(REJECTED).build();
        var command = aRejectVersionCommand().versionId(version.id()).build();
        given(versionRepository.getAndLock(version.id())).willReturn(version);

        // when/then
        assertThatThrownBy(() -> handler.handle(command))
            .isInstanceOf(VersionRejectedException.class);
        then(reviewLogRepository).shouldHaveNoInteractions();
    }
}
```

### 14.3 Test Fixtures with Builder Pattern

```java
// In src/testFixtures/java/
public class VersionBuilder {

    private VersionId id = new VersionId(UUID.randomUUID());
    private InstrumentId instrumentId = new InstrumentId(UUID.randomUUID());
    private GenerationId generationId = SOME_GENERATION_ID;
    private Fingerprint fingerprint = new Fingerprint("some-fingerprint");
    private EffectivePeriod effectivePeriod = new EffectivePeriod(LocalDate.of(2024, 6, 30), null);
    private ReviewStatus reviewStatus = ReviewStatus.NOT_YET_REVIEWED;

    public VersionBuilder withEffectivePeriod(EffectivePeriod effectivePeriod) {
        this.effectivePeriod = effectivePeriod;
        return this;
    }

    public VersionBuilder withReviewStatus(ReviewStatus reviewStatus) {
        this.reviewStatus = reviewStatus;
        return this;
    }

    public Version build() {
        return new Version(id, instrumentId, generationId, fingerprint, effectivePeriod, reviewStatus, BASE_TIME);
    }
}

// Static factory for fluent syntax
public class ReviewFixtures {

    public static RejectVersionCommand.RejectVersionCommandBuilder aRejectVersionCommand() {
        return RejectVersionCommand.builder()
            .versionId(new VersionId(UUID.randomUUID()))
            .reviewer(SOME_REVIEWER)
            .reason("Article 45(2) is missing from the parsed text")
            .at(BASE_TIME);
    }
}
```

### 14.4 Predefined Fixture Constants

```java
public class TenantProfileRequestFixture {

    public static final TenantProfileRequest SOME_TENANT_PROFILE =
        tenantProfileRequestBuilder().build();

    public static TenantProfileRequest.TenantProfileRequestBuilder tenantProfileRequestBuilder() {
        return TenantProfileRequest.builder()
            .jurisdictions(List.of("EU", "US-NY"))
            .coins(List.of(coinRequestBuilder()
                .name("SOME-EUR-COIN")
                .businessActivities(Set.of(SOME_BUSINESS_ACTIVITY))
                .build()));
    }
}
```

### 14.5 Parameterized Tests

```java
@ParameterizedTest
@MethodSource("authenticatedUsers")
void shouldMapAuthenticatedUser(
        AuthenticatedUser input, AuthUser expected) {
    var result = authUserMapper.map(input);
    assertThat(result).usingRecursiveComparison().isEqualTo(expected);
}

static Stream<Arguments> authenticatedUsers() {
    var tenantId = new TenantId(UUID.randomUUID());
    return Stream.of(
        Arguments.of(
            getAuthenticatedUser(null, null),
            AuthUser.builder().authorities(Set.of()).build()
        ),
        Arguments.of(
            getAuthenticatedUser(tenantId, Set.of("ROLE_MEMBER")),
            AuthUser.builder().tenantId(tenantId).authorities(Set.of("ROLE_MEMBER")).build()
        )
    );
}
```

### 14.6 Exception Handler Tests

The handler extends `ResponseEntityExceptionHandler`, so test it through MockMvc, not by calling its methods. The test controller is a static nested class: Boot's `TestTypeExcludeFilter` keeps it out of every other test context.

```java
@Import(GlobalExceptionHandlerIT.ErrorProbeController.class)
class GlobalExceptionHandlerIT extends RestControllerAbstractTest {

    @Test
    @SneakyThrows
    void shouldReturnSanitized500ForUnmappedDomainException() {
        var result = mockMvc.perform(get("/probe/domain-exception")).andReturn();

        assertApiError(result, INTERNAL_SERVER_ERROR, "SCA-ANS-0050", "Internal Server Error");
    }

    @Test
    @SneakyThrows
    void shouldReturn400WithDetailsForInvalidPathVariable() {
        var result = mockMvc.perform(get("/probe/items/{id}", "x")).andReturn();

        assertApiError(result, BAD_REQUEST, "SCA-ANS-0001", "Invalid request content",
                Map.of("id", List.of("size must be between 2 and 8")));
    }

    @RestController
    static class ErrorProbeController {

        @GetMapping("/probe/domain-exception")
        void domainException() {
            throw new ProbeDomainException("secret detail");
        }

        @GetMapping("/probe/items/{id}")
        void item(@PathVariable @Size(min = 2, max = 8) String id) {}
    }

    static class ProbeDomainException extends RuntimeException {
        ProbeDomainException(String message) {
            super(message);
        }
    }
}
```

### 14.7 Integration Test with Test Profile

```java
@SpringBootTest
@ActiveProfiles("test")
class VersionRepositoryIntegrationTest {

    @Autowired
    private VersionRepository versionRepository;

    @Test
    void shouldSaveAndRetrieveVersion() {
        var version = new VersionBuilder().build();
        versionRepository.save(version);

        var found = versionRepository.findById(version.id());
        assertThat(found).isPresent().get()
            .usingRecursiveComparison()
            .isEqualTo(version);
    }
}
```

### 14.8 AssertJ Recursive Comparison

```java
// Deep comparison with custom comparators
assertThat(actual)
    .usingRecursiveComparison()
    .ignoringFields("createdAt", "updatedAt")
    .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
    .isEqualTo(expected);
```

### Key Rules
- **JUnit 5 + Mockito + AssertJ** — the testing trinity.
- **Given-When-Then** pattern with BDD Mockito (`given()`, `then().should()`).
- **Test fixtures in `src/testFixtures/`** — shared across modules via `testFixturesApi`.
- **Builder pattern** for test data — never use raw constructors in tests.
- **Parameterized tests** with `@MethodSource` for data-driven testing.
- **`usingRecursiveComparison()`** — prefer over manual field assertions.
- **Test profile** with Testcontainers PostgreSQL (pgvector image) for integration tests; H2 cannot run pgvector or PostgreSQL full-text queries.

---

## 15. Observability (Metrics, Tracing, Logging)

### Problem
When something breaks in production, there's no visibility into what's happening inside the backend or its outbound calls.

### Solution — Micrometer + Prometheus + Actuator + Sentry + SLF4J

### 15.1 Actuator Configuration

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health, info, loggers, metrics, prometheus, sentry
  endpoint:
    health:
      probes:
        enabled: true
  metrics:
    distribution:
      percentiles:
        http.server.requests: 0.5, 0.9, 0.95, 0.99
      percentiles-histogram:
        http.server.requests: true
```

### 15.2 AOP-Based Metrics

```java
// Auto-configured beans
@Bean
public TimedAspect timedAspect(MeterRegistry registry) {
    return new TimedAspect(registry);
}

@Bean
public CountedAspect countedAspect(MeterRegistry registry) {
    return new CountedAspect(registry);
}

// Usage on service methods
@Timed(value = "question.run", description = "Time to run a Question to an Answer")
public Answer run(QuestionId questionId) { ... }

@Counted(value = "answer_record.count", description = "Number of Answer records written")
public void write(CreateAnswerRecordCommand command) { ... }
```

### 15.3 Health Probes

```yaml
management:
  endpoint:
    health:
      probes:
        enabled: true
      group:
        liveness:
          include: livenessState
        readiness:
          include: readinessState, db      # Include database health
```

### 15.4 Sentry Error Tracking

```java
// Auto-configured via spring-boot-starter-sentry
// Custom actuator endpoint for Sentry health
@Component
public class SentryInitExceptionActuatorEndpoint { ... }
```

### 15.5 Tracing and Retries on Outbound `RestClient` Calls

Fetching official sources needs observation, retries and backoff. Build every `RestClient` from the auto-configured `RestClient.Builder` so Micrometer Observation (metrics + trace propagation) is applied, and keep the client inside a package-private adapter behind a domain port.

```java
// Domain port
public interface OfficialSourceFetcher {
    FetchedDocument fetch(SourceLocator locator);
}

// Infrastructure adapter — package-private
@Component
@RequiredArgsConstructor
class EurLexSourceFetcherAdapter implements OfficialSourceFetcher {

    private final RestClient eurLexRestClient;   // built from RestClient.Builder in a @Configuration class

    @Override
    @Retryable(includes = TransientFetchException.class, maxRetries = 4, delay = 1000, multiplier = 2)
    public FetchedDocument fetch(SourceLocator locator) {
        return eurLexRestClient.get()
            .uri(locator.path())
            .retrieve()
            .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                throw new TransientFetchException(res.getStatusCode());
            })
            .body(FetchedDocument.class);
    }
}

// Enable Spring Framework 7 resilience annotations once
@Configuration
@EnableResilientMethods
class ResilienceConfig {}
```

- Retry only transient failures (5xx, timeouts, 429 honouring `Retry-After`); never retry 4xx.
- Set connect/read timeouts explicitly on the request factory.
- Use Resilience4j (`@CircuitBreaker`) only if a source needs a circuit breaker; do not use Spring Cloud CircuitBreaker.

### 15.6 Logging

```java
@Slf4j  // Lombok annotation — generates private static final Logger log
@Service
public class QuestionRunner {

    public void run(RunQuestionCommand command) {
        log.info("Running question: questionId={}, asOfDate={}",
            command.questionId(), command.asOfDate());
        // ...
        log.warn("No effective version: instrumentId={}, asOfDate={}", instrumentId, asOfDate);
        log.error("Unexpected error running question", exception);
    }
}
```

### Key Rules
- **`@Slf4j`** on every class — Lombok-generated logger.
- **`@Timed` / `@Counted`** for business metrics via AOP.
- **Prometheus** as the metrics registry — scraped by Prometheus, visualized in Grafana.
- **Actuator endpoints** exposed selectively — never expose all.
- **Health probes** for liveness/readiness.
- **Outbound HTTP** via `RestClient` built from the observed `RestClient.Builder`, with `@Retryable` exponential backoff on transient failures.
- **Sentry** for error aggregation and alerting.
- **Structured log messages** — use parameterized logging, never string concatenation.

---

## 16. Database Migrations

### Problem
Database schema changes are applied manually or inconsistently across environments.

### Solution — Flyway with Versioned Migrations

### 16.1 Migration File Location

```
src/main/resources/db/migration/
├── V1__SCA-12_create_version_table.sql
├── V2__SCA-15_create_answer_record_table.sql
└── V3__SCA-21_add_effective_to_column.sql
```

### 16.2 Migration Naming Convention

```
V{version}__{TICKET}_{description}.sql

Examples:
V1__SCA-12_create_version_table.sql
V2__SCA-14_add_index_on_instrument_id.sql
V3__SCA-30_add_review_status_column.sql

Repeatable migrations:
R__create_views.sql
```

### 16.3 Flyway Configuration

```yaml
spring:
  flyway:
    enabled: true
    locations: classpath:db/migration
    baseline-on-migrate: true
    validate-on-migrate: true
```

### 16.4 Partition Management (Time-Based Tables)

```yaml
partition-management:
  partition-name-format: "'p_'yyMM"    # Monthly: p_2603
  # or
  partition-name-format: "'p_'yyMMdd"  # Daily: p_260325
```

### Key Rules
- **Flyway** for all schema migrations — versioned, immutable SQL files.
- **One migration per change** — never modify an existing migration file.
- **Naming**: `V{incrementing}__{TICKET}_{snake_case_description}.sql`.
- **One PostgreSQL schema** for the backend — enable the `vector` extension (pgvector) in an early migration, and create full-text (`tsvector` + GIN) and vector indexes in migrations, never at runtime.

---

## 17. Configuration Management

### Problem
Configuration is hardcoded, environment-specific, or scattered across code.

### Solution — Spring Profiles + Externalized Configuration

### 17.1 Application YAML Structure

```yaml
# application.yml — defaults
spring:
  application:
    name: {service-name}
  jpa:
    open-in-view: false
    hibernate:
      ddl-auto: validate
  datasource:
    url: jdbc:postgresql://localhost:5432/{service_name}
    username: ${DB_USERNAME:postgres}
    password: ${DB_PASSWORD:postgres}

server:
  port: 8080

# application-local.yml — local dev overrides
# application-test.yml — test overrides
# application-prod.yml — production overrides
```

### 17.2 Test Profile

```yaml
# application-test.yml — datasource comes from Testcontainers (pgvector/pgvector image)
# via @ServiceConnection; Flyway runs the real migrations.
spring:
  jpa:
    hibernate:
      ddl-auto: validate
  flyway:
    enabled: true
```

### 17.3 Custom Configuration Properties

```java
@ConfigurationProperties(prefix = "sources.eur-lex")
public record EurLexSourceProperties(
    URI baseUrl,
    Duration connectTimeout,
    Duration readTimeout
) {}
```

### 17.4 Spring Configuration Metadata

```json
// META-INF/spring-configuration-metadata.json — for IDE support
{
  "properties": [
    {
      "name": "sources.eur-lex.base-url",
      "type": "java.net.URI",
      "description": "Base URL of the official EUR-Lex machine channel"
    }
  ]
}
```

### Key Rules
- **`application.yml`** for defaults, profile-specific files for overrides.
- **Environment variables** for secrets (`${DB_PASSWORD:default}`).
- **`@ConfigurationProperties`** for typed configuration — never use `@Value` for complex config.
- **`open-in-view: false`** always.
- **`ddl-auto: validate`** in production — schema managed by Flyway.

---

## 18. Infrastructure & Deployment

> **This project:** stage 1 runs locally on Docker Compose. Stage 2 runs on AWS (PRD decision 38, [0011](../adr/0011-staged-hosting-and-data-restriction.md)), but its infrastructure isn't designed yet, so the Kubernetes and ECR material below is reference only until then. Only the Docker image guidance applies now.

### Problem
The backend is deployed inconsistently, with manual Docker builds and ad-hoc configuration.

### Solution — Standardized Docker + Kubernetes + GitOps

### 18.1 Dockerfile Template

```dockerfile
# Dockerfile.base — shared base image
FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S app && adduser -S app -G app
USER app

# Dockerfile.service — application image
FROM base:latest
ARG JAR_FILE=*.jar
COPY ${JAR_FILE} app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### 18.2 Multi-Architecture Build

```bash
docker buildx build \
  --platform "linux/amd64,linux/arm64" \
  --file Dockerfile.service \
  --build-arg JAR_FILE=build/libs/*.jar \
  --tag ${ECR_REPO}:${GIT_SHA} \
  --push .
```

### 18.3 AWS ECR Configuration

```bash
# Create the image repository
aws ecr create-repository \
  --repository-name ${SERVICE_NAME} \
  --image-scanning-configuration scanOnPush=true \
  --image-tag-mutability IMMUTABLE
```

### Key Rules
- **Immutable image tags** — tag with git SHA, never `latest` in production.
- **Multi-arch builds** — support both `amd64` and `arm64`.
- **Scan on push** — every image scanned for vulnerabilities.
- **Minimal base image** — Alpine-based JRE, non-root user.

---

## 19. Inter-Service Communication

Feign and Spring Cloud are not adopted, and the two deployables never call each other. Outbound HTTP to official sources uses `RestClient` in package-private adapters (see sections 2 and 15.5).

---

## 20. Workflow Orchestration

### Problem
Multi-step processes (a Question run, a Generation switch) need explicit, testable state transitions.

### Solution — Immutable Record Transitions by Default; Spring State Machine Optional

The default is the record pattern from section 3: each transition is a method on the aggregate record that checks the current state and returns a new instance via `toBuilder()`, and a command handler (section 4) persists it inside `@Transactional`. Reach for a state machine only when the lifecycle has many states with guarded, choice-based transitions. Temporal and Camunda are not adopted (no durable cross-service workflows; the Library pipeline and Question runs are driven by the database, see the system design §8 and §13).

```java
@Builder(toBuilder = true)
public record Question(QuestionId id, QuestionStatus status, Instant updatedAt) {

    public Question startRun(Instant now) {
        if (status != QuestionStatus.QUEUED) {
            throw new IllegalQuestionTransitionException(id, status, QuestionStatus.RUNNING);
        }
        return toBuilder().status(QuestionStatus.RUNNING).updatedAt(now).build();
    }
}
```

### 20.1 State Machine (optional, for complex lifecycles)

```java
// Illustrative: a finer-grained Question run, if it ever needs one
// (the designed states are asked → queued → running → needs clarification | answered | failed)
public enum QuestionRunStates {
    ASKED,
    QUEUED,
    WAITING_FOR_CAPACITY,
    RETRIEVING,
    FOLLOWING_CROSS_REFERENCES,
    DRAFTING,
    CHECKING_CLAIMS,
    REDRAFTING,
    NEEDS_CLARIFICATION,
    ANSWERED,
    FAILED
}

// Events that trigger state transitions
public enum QuestionRunEvents {
    QUEUE, ADMIT, RETRIEVE, FOLLOW, DRAFT,
    CHECK, REDRAFT, ASK_CLARIFYING_QUESTION,
    ANSWER, FAIL, RETRY
}
```

```java
// State machine handler
@Component
@RequiredArgsConstructor
@Slf4j
public class PersistStateHandler implements QuestionRunService {

    private final FactoryPersistStateMachineHandler<QuestionRunStates, QuestionRunEvents> handler;
    private final QuestionRunStateRepository repository;
    private final GenericPersistStateChangeListener<QuestionRunStates, QuestionRunEvents> listener =
        new LocalPersistStateChangeListener();

    @PostConstruct
    public void init() {
        this.handler.addPersistStateChangeListener(listener);
    }

    @Override
    public void process(RunQuestionCommand command) { ... }

    @Override
    public void process(UUID questionId, QuestionRunEvents event) { ... }
}
```

> The state machine uses **choice-based transitions** with guards for decision points
> (e.g., "did every claim pass the check?", "is a Clarifying question needed?").

### Key Rules
- **Default**: transitions are methods on the immutable aggregate record returning a new instance; no state-machine class.
- **Spring State Machine is optional** — only for lifecycles with many guarded transitions.
- **No Temporal, no Camunda** — not adopted in this project.

---

## 21. Caching

Not adopted in this project: there's no Redis (engineering-decisions ADR-020). If a cache becomes necessary, use Spring's `@Cacheable` with an in-process provider and record the decision in `../adr/`.

---

## 22. Feature Flags

### Problem
Deploying incomplete features or risky changes requires a way to toggle functionality without redeployment.

### Solution — LaunchDarkly Integration

### 22.1 Feature Flag Client

> Feature flag client interface — implement with LaunchDarkly, Unleash, or a simple config-based toggle

```java
public interface FeatureFlagClient {
    String getFlagValue(String featureFlagKey, String defaultValue);
    Boolean getFlagValue(String featureFlagKey, Boolean defaultValue);
    Integer getFlagValue(String featureFlagKey, Integer defaultValue);
    Double getFlagValue(String featureFlagKey, Double defaultValue);
    LDValue getFlagValue(String featureFlagKey, LDValue defaultValue);
}

// Implementation
public record LaunchDarklyFeatureFlagClient(
    LDClientInterface launchDarklyClient,
    String username
) implements FeatureFlagClient { ... }
```

### 22.2 Usage in Services

```java
@Service
@RequiredArgsConstructor
public class AnswerDraftingService {

    private final FeatureFlagClient featureFlags;

    public Draft draft(DraftAnswerCommand command) {
        if (featureFlags.getFlagValue("enable-new-drafting-prompt", false)) {
            return draftWithNewPrompt(command);
        }
        return draftWithCurrentPrompt(command);
    }
}
```

### Key Rules
- **Wrap feature flag access in a port interface** — not directly coupled to LaunchDarkly.
- **Default values always provided** — service works if flag service is down.
- **Clean up flags** — remove flag checks once feature is fully rolled out.

---

## 23. File Naming & Package Conventions

### Problem
Inconsistent naming makes it hard to find classes and understand their purpose.

### Solution — Standard Naming Conventions

### Package Structure

```
{service.package}/
├── domain/
│   ├── command/
│   │   └── ReviewCommandHandler.java          # Command handler interface
│   ├── review/                                # Aggregate subpackage
│   │   ├── ReviewLogEntry.java                # Aggregate record (@Builder(toBuilder = true))
│   │   ├── ReviewService.java                 # Domain service (@Service)
│   │   ├── RejectVersionCommandHandler.java   # Command handler (@Component)
│   │   ├── ReviewEventHandler.java            # Event handler (@Component)
│   │   └── ReviewLogRepository.java           # Repository port (interface)
│   ├── version/
│   │   ├── model/
│   │   │   └── Version.java                   # Aggregate record (@Builder(toBuilder = true))
│   │   ├── VersionService.java                # Domain service (@Service)
│   │   ├── ApproveGenerationCommandHandler.java  # (@Component)
│   │   └── VersionRepository.java             # Repository port (interface)
│   ├── common/
│   │   ├── EffectivePeriod.java               # Value object record (@Builder(toBuilder = true))
│   │   ├── VersionId.java                     # Type-safe ID record
│   │   └── TenantId.java                      # Tenant ID record
│   └── event/
│       └── QuestionStatusEvent.java           # Domain event record
├── application/
│   ├── controller/
│   │   ├── VersionReviewController.java       # REST controller
│   │   ├── GlobalExceptionHandler.java        # @RestControllerAdvice
│   │   └── validator/
│   │       └── TenantProfileValidationHandler.java
│   ├── dto/
│   │   ├── CreateQuestionRequest.java         # Request record
│   │   └── VersionResponse.java               # Response record
│   └── mapper/
│       └── VersionResponseMapper.java         # MapStruct mapper
├── infrastructure/
│   ├── VersionRepositoryAdapter.java          # Implements domain port (@Repository, package-private)
│   ├── VersionJpaRepository.java              # Spring Data interface
│   ├── VersionEntity.java                     # JPA entity (@Entity)
│   ├── VersionEntityMapper.java               # MapStruct entity mapper
│   ├── QuestionStatusSpringEventPublisher.java  # In-process event publisher (@Component, package-private)
│   └── EurLexSourceFetcherAdapter.java        # RestClient adapter behind a domain port (ingester, package-private)
└── config/
    └── ServiceConfiguration.java              # @Configuration
```

### Class Naming Conventions

| Type | Pattern | Example |
|------|---------|---------|
| Aggregate | `{Name}` | `Version`, `Question`, `AnswerRecord` |
| Value Object | `{Name}` (record) | `EffectivePeriod`, `ProvisionPath`, `Citation` |
| Type-Safe ID | `{Aggregate}Id` (record) | `VersionId`, `QuestionId` |
| Domain Event | `{Name}Event` (record) | `QuestionStatusEvent` |
| Repository Port | `{Aggregate}Repository` (interface) | `VersionRepository` |
| Read-Only Repo | `{Aggregate}ReadOnlyRepository` | `VersionReadOnlyRepository` |
| JPA Entity | `{Aggregate}Entity` | `VersionEntity` |
| JPA Repository | `{Aggregate}JpaRepository` | `VersionJpaRepository` |
| Repository Adapter | `{Aggregate}RepositoryAdapter` | `VersionRepositoryAdapter` |
| Entity Mapper | `{Aggregate}EntityMapper` | `VersionEntityMapper` |
| Command | `{Action}{Aggregate}Command` | `CreateAnswerRecordCommand` |
| Command Handler | `{Action}CommandHandler` | `RejectVersionCommandHandler` |
| Query Service | `{Feature}SearchService` | `AnswerRecordSearchService` |
| Controller | `{Feature}Controller` | `VersionReviewController` |
| Request DTO | `{Action}Request` | `CreateQuestionRequest` |
| Response DTO | `{Feature}Response` | `VersionResponse` |
| Response Mapper | `{Feature}ResponseMapper` | `VersionResponseMapper` |
| Event Publisher | `{Event}Publisher` | `QuestionStatusSpringEventPublisher` |
| Outbound HTTP Adapter | `{Source}{Port}Adapter` | `EurLexSourceFetcherAdapter` |
| Test Fixture | `{Class}Builder` / `{Class}Fixture` | `VersionBuilder`, `ReviewFixtures` |
| Exception | `{Domain}Exception` | `VersionNotEffectiveException` |

### Annotation Checklist per Class Type

| Class Type | Required Annotations |
|------------|---------------------|
| Domain Aggregate/VO (record) | `@Builder(toBuilder = true)` (Lombok only — framework-free) |
| Domain Command (record) | `@Builder(toBuilder = true)` (Lombok only) |
| Domain Event (record) | None, or `@Builder(toBuilder = true)` |
| Domain Service (class) | `@Slf4j @Service @RequiredArgsConstructor` |
| Domain Command Handler (class) | `@Slf4j @Component @RequiredArgsConstructor`, `@Transactional` on the handle method |
| Domain Event Handler (class) | `@Component @RequiredArgsConstructor` |
| Controller | `@Slf4j @RestController @RequiredArgsConstructor @RequestMapping(...)` (no class-level `@Validated`) |
| Exception Handler | `@Slf4j @RestControllerAdvice` |
| Repository Adapter | `@Repository @RequiredArgsConstructor`, package-private class |
| Event Publisher | `@Component @RequiredArgsConstructor`, package-private class |
| Outbound HTTP Adapter | `@Component @RequiredArgsConstructor`, package-private class, `@Retryable` on transient calls |
| MapStruct Mapper | `@Mapper(componentModel = ComponentModel.SPRING)` |
| JPA Entity | `@Entity @Table @Getter @NoArgsConstructor(access = PROTECTED)` |
| Config Class | `@Configuration` |
| Unit Test | `@ExtendWith(MockitoExtension.class)` |
| Integration Test | `@SpringBootTest @ActiveProfiles("test")` |

---

## Quick Reference — Decision Matrix

| Scenario | Pattern to Use |
|----------|---------------|
| New module | Hexagonal + DDD + CQRS module structure |
| New entity | Record aggregate + JPA entity in infra; `TenantedUuid` ID for tenant-scoped user data; Library data is keyed by `(generation_id, Version identity)` and Provision path, never by a database-generated id (project ADR 0020) |
| New API endpoint | Controller (application) → Command Handler / Service (domain) → Repository Adapter (infra) |
| State mutation | Command object → Command Handler (domain layer) with `@Transactional` → record transition returns new instance |
| Data query | Query Service with `@Transactional(readOnly = true)` |
| In-process domain event | EventPublisher port + `ApplicationEventPublisher` adapter |
| Outbound HTTP (official sources) | Domain port + package-private `RestClient` adapter with `@Retryable` backoff |
| Complex workflow | Immutable record transitions (default); Spring State Machine optional |
| New test | Builder fixture + Given-When-Then + Mockito BDD |
| Schema change | Flyway migration `V{n}__{TICKET}_{description}.sql` |
| Feature toggle | FeatureFlagClient port + LaunchDarkly adapter |
| Caching | Not adopted (no Redis); HTTP Cache-Control only |
| Error response | Throw a plain domain exception → `GlobalExceptionHandler` maps its type to a status and code → `ApiError` |

---

## Anti-Patterns to Avoid

| Anti-Pattern | What to Do Instead |
|-------------|-------------------|
| Business logic in controller | Move to domain aggregate or domain service/handler |
| `@Autowired` in production code | Use `@RequiredArgsConstructor` (constructor injection) |
| JPA annotations in domain records | Keep domain aggregates/VOs free of `@Entity`/`@Table` — JPA lives in infrastructure |
| `@Entity` on domain model | Separate JPA entity in infrastructure, map with MapStruct |
| `RestTemplate` (deprecated) or Feign | `RestClient` in a package-private adapter behind a domain port |
| Manual JSON serialization in tests | Use the context's `JsonMapper` (Jackson 3) with symmetry tests |
| `@Transactional` on controllers | `@Transactional` directly on the domain command handler / service method (no TransactionalProxy) |
| String-typed IDs | Type-safe ID records (`VersionId`, `QuestionId`) |
| Mutable domain objects | Immutable records with `@Builder(toBuilder = true)` and `with*()` transitions |
| Catching `Exception` everywhere | Specific domain exceptions with error codes |
| `@Value("${...}")` for complex config | `@ConfigurationProperties` record |
| `open-in-view: true` | Always `false` |
| `ddl-auto: update` in production | Flyway migrations |

---
---

# APPENDIX — Prescriptive Reference for New Projects

## A1. Annotation Cheat Sheet by Layer

### Domain Layer — Records (Aggregates, VOs, Commands, Events)

| Annotation | When to Use |
|------------|-------------|
| `@Builder(toBuilder = true)` | Default on domain records — immutable copy-and-modify transitions |
| `@Builder(access = PRIVATE)` | On entities/events with static factory methods only |

### Domain Layer — Services and Handlers

| Annotation | When to Use |
|------------|-------------|
| `@Slf4j` | All domain services and handlers |
| `@RequiredArgsConstructor` | All classes with `private final` dependencies |
| `@Component` | Command handlers, event handlers |
| `@Service` | Domain services |
| `@Transactional` | Directly on handler/service methods that own transaction boundaries |

### Domain Layer — Other

| Annotation | When to Use |
|------------|-------------|
| `@Getter` + `@RequiredArgsConstructor` | Enums with fields; exception classes with metadata |
| `@NoArgsConstructor(access = PRIVATE)` | Utility classes (e.g., `ErrorCodes`, fixture classes) |

### Application Layer

| Annotation | When to Use |
|------------|-------------|
| `@RestController` + `@RequestMapping` | REST endpoints |
| `@RestControllerAdvice` | Global exception handler |
| `@ExceptionHandler` | Map one exception type to one status and code, in `GlobalExceptionHandler` |
| `@Validated(Group.class)` on one parameter | Validation groups for that body; never on the controller class |
| `@Secured` / `@RolesAllowed` | Role-based access on endpoints |
| `@AuthenticationPrincipal` | Inject authenticated user |
| `@ResponseStatus(CREATED)` | POST create endpoints |

### Infrastructure Layer — JPA Entities

| Annotation | When to Use |
|------------|-------------|
| `@Entity` + `@Table` | All JPA entity classes |
| `@NoArgsConstructor` + `@AllArgsConstructor` | Hibernate requires no-arg constructor |
| `@Getter` + `@Setter` | JPA requires getters/setters |
| `@Builder(toBuilder = true)` | Entity construction and copy |
| `@ToString(onlyExplicitlyIncluded = true)` | Avoid lazy-loading triggers in logs |
| `@Column(nullable = false, updatable = false)` | Immutable non-null fields |
| `@Enumerated(EnumType.STRING)` | All enum columns — never ordinal |
| `@JdbcTypeCode(JSON)` | JSON columns for embedded VOs |
| `@Version` | Optimistic locking on all entities |
| `@CreationTimestamp` / `@UpdateTimestamp` | Audit timestamps |

### Infrastructure Layer — Adapters

| Annotation | When to Use |
|------------|-------------|
| `@Component` + `@RequiredArgsConstructor` | Repository adapters, event publishers, `RestClient` adapters — all package-private |
| `@Transactional(readOnly = true)` | Query-only adapters (class-level) |
| `@Retryable` | Outbound `RestClient` calls that can fail transiently |
| `@Mapper(componentModel = "spring")` | All MapStruct mapper interfaces |

### Test Code

| Annotation | When to Use |
|------------|-------------|
| `@SneakyThrows` | Test methods with checked exceptions |
| `@NoArgsConstructor(access = PRIVATE)` | Fixture utility classes |
| `@Builder` | Test fixture records |

---

## A2. Domain Layer Boundaries

### What IS Allowed in Domain

- `@Component`, `@Service` — DI registration for services/handlers
- `@Transactional` — transaction boundary management
- `@RequiredArgsConstructor`, `@Slf4j` — Lombok utilities
- `@Builder`, `@Builder(toBuilder = true)`, `@Getter` — Lombok on models
- Jakarta Validation on records built from external input (`@NotNull`, `@NotBlank`)

### What is NOT Allowed in Domain

- **No `@Entity`** — JPA entities belong in infrastructure
- **No `@Table`, `@Column`** — persistence details belong in infrastructure
- **No `@MappedSuperclass`** — belongs in infrastructure
- **No `@Repository` (Spring)** — domain repos are plain Java interfaces
- **No `@Configuration`** — belongs in application/config
- **No Jackson annotations** — no `@JsonProperty`, `@JsonInclude` on domain records
- **No `@RestController`** — belongs in application layer

---

## A3. JPA Patterns Reference

### Entity Base Classes

Define in `infrastructure/db/common/`. Choose the base class that fits your entity:

```java
// Simple UUID entity with optimistic locking
@MappedSuperclass
public abstract class UuidEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    protected UUID id;

    @Version
    protected Long version;
}

// UUID entity with audit timestamps
@MappedSuperclass
public abstract class TimestampedUuidEntity extends UuidEntity {
    @CreationTimestamp
    protected Instant createdAt;

    @UpdateTimestamp
    protected Instant updatedAt;
}
```

### Column Patterns

```java
@Column(nullable = false)                      // standard non-null
@Column(updatable = false)                     // immutable after insert
@Column(nullable = false, updatable = false)   // non-null + immutable
@Column(name = "`key`")                        // escaped SQL reserved word
@Column(columnDefinition = "text")             // text column
@Enumerated(EnumType.STRING)                   // always STRING, never ORDINAL
```

### Locking

```java
// Optimistic — on all entities via @Version
@Version
protected Long version;

// Pessimistic — on repository query methods when needed
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT e FROM Entity e WHERE e.id = :id")
Optional<Entity> findByIdForUpdate(@Param("id") UUID id);
```

### Custom Queries

```java
@Modifying
@Query("update Entity e set e.status = :status where e.id = :id")
int updateStatus(@Param("id") UUID id, @Param("status") Status status);

@Modifying
@Query("delete from Entity e where e.updatedAt <= :cutoff")
@Transactional
int deleteOlderThan(@Param("cutoff") Instant cutoff);
```

### Upsert Pattern (PostgreSQL)

```java
@Entity
@SQLInsert(sql = """
    INSERT INTO embedding_cache (...) VALUES (?, ?, ?)
    ON CONFLICT (passage_fingerprint, embedding_model)
    DO UPDATE SET updated_at = excluded.updated_at""")
public class EmbeddingCacheEntity implements Persistable<EmbeddingCacheEntityId> {
    @Override
    public boolean isNew() { return true; }
}
```

### AttributeConverter (Custom Type Mapping)

```java
@Converter
class MetadataAttributeConverter implements AttributeConverter<Map<String, Object>, String> {
    @Override
    public String convertToDatabaseColumn(Map<String, Object> map) {
        return map == null ? null : OBJECT_MAPPER.writeValueAsString(map);
    }

    @Override
    public Map<String, Object> convertToEntityAttribute(String json) {
        return json == null ? null : OBJECT_MAPPER.readValue(json, typeReference);
    }
}
```

### JPA Specification Pattern (Dynamic Queries)

```java
// Repository extends JpaSpecificationExecutor<Entity>
repository.findAll(where(anyOf(
    ids.stream()
        .map(id -> idMatches(id).and(createdAtMatches(id)))
        .toList())));

private static Specification<Entity> idMatches(EntityId id) {
    return (root, query, cb) -> cb.equal(root.get("id"), id.value());
}
```

---

## A4. Infrastructure Non-JPA Patterns

### Outbound HTTP — `RestClient`

```java
// One RestClient bean per external source, built from the observed RestClient.Builder
@Configuration
class EurLexClientConfig {
    @Bean
    RestClient eurLexRestClient(RestClient.Builder builder, EurLexSourceProperties props) {
        return builder.baseUrl(props.baseUrl().toString()).build();
    }
}
```

Adapters using the client are package-private and implement a domain port (see section 15.5). Never use `RestTemplate` (deprecated) or Feign.

### Spring AI (model connection and vector search only)

`ChatModel` and `VectorStore` are injected only into package-private infrastructure adapters behind domain ports. Retrieval per jurisdiction, date/authority filtering, claim checking and gap handling are our own domain code, not Spring AI advisors or agents (project ADR 0007).

### MapStruct (Infrastructure Entity Mappers)

```java
@Mapper(componentModel = ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface EntityMapper {
    Entity mapToEntity(DomainModel domain);
    DomainModel mapToDomain(Entity entity);
}
```

### Metrics (AOP-based)

```java
@Bean
TimedAspect timedAspect(MeterRegistry registry) { return new TimedAspect(registry); }

@Bean
CountedAspect countedAspect(MeterRegistry registry) { return new CountedAspect(registry); }

@Timed(value = "question.run", description = "Time to run a Question to an Answer")
@Counted(value = "answer_record.count", description = "Number of Answer records written")
```

---

## A5. Testing Annotations Reference

### Custom Composite Test Annotations

Define in `src/testFixtures/` to reduce boilerplate:

| Annotation | Composed Of | Purpose |
|------------|-------------|---------|
| `@ServiceTest` | `@SpringBootTest(webEnvironment = RANDOM_PORT)` + `@ActiveProfiles("test")` | Integration test base |
| `@PostgreSQLTest` | `@Testcontainers` + `@Container` with PostgreSQL (pgvector image) | DB integration tests |

### Standard JUnit 5 / Mockito / Spring Annotations

| Annotation | When to Use |
|------------|-------------|
| `@Test` | All test methods |
| `@ExtendWith(MockitoExtension.class)` | Unit tests with mocks |
| `@Mock`, `@InjectMocks` | Unit test dependency injection |
| `@Spy` | Real mappers/validators in unit tests |
| `@SpringBootTest` | Integration/business test base |
| `@AutoConfigureMockMvc` | Controller integration tests |
| `@MockitoBean`, `@MockitoSpyBean` | Replace/spy beans in Spring context |
| `@Transactional` | Auto-rollback JPA integration tests |
| `@DirtiesContext` | Business tests (full isolation) |
| `@ParameterizedTest` | Data-driven tests |
| `@Nested` | Group related tests by scenario |

### Testcontainers Setup

| Container | Dependency | Purpose |
|-----------|-----------|---------|
| PostgreSQL + pgvector | `org.testcontainers:postgresql` (image `pgvector/pgvector`) | Database, full-text and vector search integration tests |

### AssertJ TestUtils

```java
// In src/testFixtures/ — see testing-standards.md for full implementation
eqIgnoringTimestamps(expected)           // ignore all timestamp types
eqIgnoring(expected, "field1", "field2") // ignore specific fields
```
