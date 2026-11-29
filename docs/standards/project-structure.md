# Project Structure

> Physical layout of the two Java/Spring Boot deployables, the ingester and Answering, following Hexagonal Architecture.
> Agents: use this as the authoritative reference for file placement decisions.

For tech stack see [tech-stack.md](tech-stack.md). For coding rules see [coding-standards.md](coding-standards.md). For the full doc index see [README.md](README.md). Why there are two deployables: [ADR 0019](../adr/0019-two-deployables-ingester-and-answering.md) and the [system design](../design/system-design.md) §1–§5.

The backend is **two deployables in one repository and one Gradle build**. The **ingester** fetches, archives and parses official texts and publishes events; it serves no API. **Answering** holds and serves the Library and is the only service with an API (login, review, Questions, Answers, Answer records, Profiles). Each has its own database, and the only link between them is the ingester's events on Kafka ([ADR 0022](../adr/0022-events-over-kafka-with-version-bundles.md)). The React/TypeScript frontend lives outside these Gradle modules and talks only to Answering's API.

In the sections below, `{service-name}` stands for one deployable, `ingester` or `answering`. Both follow the same layout. Each deployable is a folder holding two modules: `{service-name}-app` (the Spring Boot app) and `{service-name}-api` (its contract library).

---

## 1. Gradle Multi-Module Layout

```
{repo-root}/
├── ingester/                          # Ingester deployable
│   ├── ingester-app/                  # Spring Boot app             (:ingester:ingester-app)
│   └── ingester-api/                  # java-library: event records, Version bundle and manifest formats
│                                      #                             (:ingester:ingester-api)
├── answering/                         # Answering deployable
│   ├── answering-app/                 # Spring Boot app             (:answering:answering-app)
│   └── answering-api/                 # java-library: public API contract used by the web app
│                                      #                             (:answering:answering-api)
├── web/                               # React/TypeScript web app, outside the Gradle build (npm, Vite)
├── docker/                            # Images: app.Dockerfile (deployables), web.Dockerfile (web app)
├── compose.yaml                       # The local system: `docker compose up`
├── build-logic/                       # Included build: convention plugins and their TestKit tests
├── build.gradle.kts                   # Root build file
├── settings.gradle.kts                # Module includes, toolchain resolver
├── lombok.config                      # Marks generated code for JaCoCo
└── gradle/
    ├── libs.versions.toml             # Version catalog
    ├── gradle-daemon-jvm.properties   # Daemon runs on Java 25
    └── wrapper/                       # Pinned Gradle version
```

### Module Responsibilities

| Module | Purpose | Plugin |
|--------|---------|--------|
| `ingester-app` | Ingester deployable: domain, application, infrastructure layers | `sca.spring-boot-deployable` |
| `ingester-api` | Contract between the deployables: event records with their `TOPIC`, the Version bundle and rebuild manifest formats, and the value types inside them (Provision path, Jurisdiction key, Authority label) | `sca.api-library` |
| `answering-app` | Answering deployable: domain, application, infrastructure layers | `sca.spring-boot-deployable`, `sca.evaluation-test` |
| `answering-api` | Public API contract for the web app: request/response DTOs, validators | `sca.api-library` |

Not adopted: no `-client` SDK module and no shared domain module. Each deployable has its own domain model. Answering maps Version bundle contents into its own domain records (`toDomain`).

### Module Dependency Rules

- `-api` modules have **no dependency** on any Spring Boot module, or on each other
- `ingester-app` depends on `ingester-api` via `implementation`
- `answering-app` depends on `answering-api` and `ingester-api` via `implementation`; it uses `ingester-api` only in its Kafka listeners (`application/stream/`) and bundle loader. This is the only dependency that crosses the two deployable folders
- Nothing under `ingester/` depends on anything under `answering/`
- The `-api` modules keep distinct names (`ingester-api`, `answering-api`), never just `api`: two projects with the same name and group would share Maven coordinates, and Gradle would treat them as one module

The build enforces these rules: each module's `check` runs `verifyModuleRules`, which fails on a forbidden project dependency in any configuration, or on a Spring Boot component on an `-api` module's classpath. The Spring Boot BOM, imported with `platform(...)`, is allowed, because it only constrains versions.

### Convention plugins (`build-logic/`)

Shared build configuration lives in precompiled convention plugins in the `build-logic` included build, not in a root `subprojects {}` block. Module build files hold only their plugins and dependencies.

| Plugin | Applied to | What it does |
|--------|-----------|--------------|
| `sca.java-conventions` | every module (through the plugins below) | Java 25 toolchain; Spotless on every source set (palantir-java-format, fully qualified type names replaced by imports, unused imports removed); Lombok in every source set; JUnit Jupiter from the Boot BOM; JaCoCo verification in `check` (80% line, 70% branch, excluding `*Application` and `*MapperImpl`) |
| `sca.api-library` | `ingester-api`, `answering-api` | `java-library`, `java-test-fixtures`, the module rules |
| `sca.spring-boot-deployable` | `ingester-app`, `answering-app` | Spring Boot and dependency-management plugins, `java-test-fixtures`, the `integrationTest` and `businessTest` suites (in `check`), the module rules |
| `sca.evaluation-test` | `answering-app` | The `evaluationTest` suite, which is never part of `check` or `build` |
| `sca.module-rules` | every module (through the plugins above) | The module dependency rules |

The plugins read versions from `gradle/libs.versions.toml`. Their behaviour is tested by Gradle TestKit functional tests in `build-logic/src/functionalTest/`, which the root `check` runs.

### Deployable App Module `build.gradle.kts`

The template below is for one deployable. The two differ in their dependencies:
- **`ingester-app`:** Tika and PDFBox for parsing, ShedLock, Spring Kafka and the namastack outbox starter (producer side), the object storage client. It has no web API, no pgvector and makes no Claude calls. It has Spring MVC and actuator only to serve health on a management port; it serves no application port (`server.port: -1`).
- **`answering-app`:** the Anthropic model starter, pgvector, `ingester-api`, Spring Kafka (consumer side), Spring Session JDBC, Spring Security for login. It has no Tika or PDFBox.

Both reach the self-hosted embedding model through an `EmbeddingPort` ([ADR 0021](../adr/0021-self-hosted-embedding-model.md)).

This is the eventual shape. Each dependency is added by the ticket that first uses it.

```kotlin
plugins {
    id("sca.spring-boot-deployable")
}

dependencies {
    implementation(project(":{service-name}:{service-name}-api"))

    // Spring Boot starters
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    // Boot 4 auto-configures Flyway only through its starter; flyway-core alone no longer triggers it
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // AI: model connection and vector search only (ADR 0007)
    implementation(platform(libs.spring.ai.bom))
    implementation("org.springframework.ai:spring-ai-starter-model-anthropic")
    implementation("org.springframework.ai:spring-ai-starter-vector-store-pgvector")

    // Parsing
    implementation(libs.tika.core)
    implementation(libs.pdfbox)

    // Mapping
    implementation(libs.mapstruct)
    annotationProcessor(libs.mapstruct.processor)

    // Test fixtures: the shared Testcontainers setup (testing-standards.md §8)
    testFixturesApi(testFixtures(project(":{service-name}:{service-name}-api")))
    testFixturesApi("org.springframework.boot:spring-boot-starter-test")
    testFixturesApi("org.testcontainers:testcontainers-postgresql")
    testFixturesApi("org.testcontainers:testcontainers-kafka")
    testFixturesImplementation("org.assertj:assertj-core")
    testFixturesImplementation("org.mockito:mockito-core")

}
```

---

## 2. Source Set Layout

Each deployable has these source sets for its test tiers. Directories are kebab-case and task names camelCase:

```
{service-name}/{service-name}-app/src/
├── main/
│   ├── java/                          # Production code
│   └── resources/
│       ├── application.yml            # Base config
│       └── db/migration/              # Flyway: V{N}__{TICKET}_{description}.sql
├── test/
│   ├── java/                          # Unit tests (Mockito, no Spring context)
│   └── resources/
├── testFixtures/
│   ├── java/                          # Shared fixtures, stubs, base test classes
│   └── resources/
│       └── application-test.yml       # Test profile, shared by the integration and business tiers
├── integration-test/
│   └── java/                          # Integration tests (Spring context, DB, WireMock)
├── business-test/
│   ├── java/                          # End-to-end business tests (real server)
│   └── resources/
│       └── batch/                     # Test data files (CSV, etc.)
└── evaluation-test/                   # Answering only: scoring with the real model (@Tag("evaluation"))
    └── java/
```

### Gradle Test Tasks

The tiers are JVM Test Suites declared by `sca.spring-boot-deployable` and `sca.evaluation-test`:

| Task | Source set | Run by `check` / `build` |
|------|-----------|-------------------------|
| `test` | `src/test` | yes |
| `integrationTest` | `src/integration-test` | yes, after `test` |
| `businessTest` | `src/business-test` | yes, after `integrationTest` |
| `evaluationTest` | `src/evaluation-test` (Answering only) | never. Run it with `./gradlew evaluationTest`. It passes when it finds no tests |

Every tier can use the deployable's `testFixtures`. Coverage counts `test`, `integrationTest` and `businessTest`, never `evaluationTest`.

---

## 3. Package Tree

**Root package:** `dev.stablecoin.agent`. Each deployable has its own sub-package under it: `dev.stablecoin.agent.ingester` and `dev.stablecoin.agent.answering`. The trees below write that deployable package as `{service.package}`; the tree is the same for both.

```
{service.package}/
│
├── {Service}Application.java              # @SpringBootApplication main class
│
├── application/                            # Input adapters (driving side)
│   ├── config/
│   │   └── WebConfig.java                 # Argument resolvers; CORS only if a client is ever served from another origin (the web app uses one origin, #9)
│   ├── security/
│   │   └── Roles.java                     # Role constants
│   ├── controller/
│   │   ├── GlobalExceptionHandler.java    # @RestControllerAdvice
│   │   ├── ErrorCodes.java                # Structured error code constants
│   │   ├── {resource}/
│   │   │   ├── {Resource}Controller.java  # @RestController
│   │   │   ├── handler/                   # Controller-level command handlers
│   │   │   └── mapper/                    # DTO <-> domain mappers
│   │   └── {other-resource}/
│   └── job/
│       └── {Scheduled}Job.java            # @Scheduled cron jobs
│
├── domain/                                 # Core business logic (innermost layer)
│   ├── {aggregate}/
│   │   ├── {Aggregate}CommandHandler.java # Orchestrates domain operations (@Transactional here)
│   │   ├── {Aggregate}CreationService.java # Factory for new aggregates
│   │   ├── {Aggregate}Repository.java     # Repository port (interface)
│   │   ├── {Aggregate}Validator.java      # Business validation rules
│   │   ├── {Aggregate}QueryHandler.java   # Read-side queries
│   │   ├── mapper/
│   │   └── model/
│   │       ├── core/                      # Aggregate root + value objects (records)
│   │       ├── events/                    # Commands, and in-process domain events if needed
│   │       └── query/                     # Query parameter objects
│   ├── common/
│   │   ├── {Capability}Provider.java      # Shared port interfaces
│   │   └── model/                         # Shared value objects
│   ├── exceptions/                        # Domain-specific exceptions
│   └── statemachine/                      # Optional: only if an aggregate has a genuinely complex lifecycle
│
└── infrastructure/                         # Output adapters (driven side)
    ├── client/
    │   ├── {source}/
    │   │   ├── {Source}Adapter.java       # Package-private; implements domain port using RestClient
    │   │   └── {ResponseDto}.java         # External response models
    │   └── mapper/
    ├── db/
    │   ├── {aggregate}/
    │   │   ├── {Aggregate}Entity.java     # JPA @Entity
    │   │   ├── {Aggregate}JpaRepository.java # Spring Data interface
    │   │   ├── {Aggregate}RepositoryAdapter.java # Package-private; implements domain port
    │   │   └── mapper/                    # Entity <-> domain mappers
    │   └── common/
    └── common/
```

The ingester has no `application/controller/`. It serves no API (ADR 0019), so it has no `GlobalExceptionHandler`, and its `ErrorCodes` sits in `domain/exceptions/`.

Messaging: the ingester has `domain/port/EventPublisher.java` and `infrastructure/messaging/` (outbox publisher and handler). Answering has `application/stream/` for its Kafka listeners. See the [system design](../design/system-design.md) §3 and the [ArcPay outbox reference](../reference/arcpay-events-outbox-kb.md).

---

## 4. API Module Package Tree

```
{service.package}.api.model/
├── Create{Resource}Request.java           # @Valid request DTOs
├── {Resource}Response.java                # Response DTOs
├── {Resource}View.java                    # List/summary DTOs
├── common/
│   ├── {Status}Enum.java                  # Status enumerations
│   └── {Type}Enum.java                    # Type enumerations
└── validator/
    ├── ErrorMessages.java                 # Validation error message constants
    ├── {Custom}Validator.java             # ConstraintValidator implementations
    └── @Valid{Annotation}.java            # Custom validation annotations
```

**API test fixtures** (`{service-name}/{service-name}-api/src/testFixtures/java/`):

```
{service.package}.api.model/
├── {Resource}Fixtures.java
├── {Resource}RequestFixtures.java
└── CommonFixtures.java
```

---

## 5. Test Fixtures Package Tree

Located in `{service-name}/{service-name}-app/src/testFixtures/java/`:

```
{service.package}.test/
├── FullContextIntegrationTest.java        # Integration test base class
├── RestControllerAbstractTest.java        # Controller test base (extends above)
├── TestUtils.java                         # eqIgnoringTimestamps, eqIgnoring utilities
├── commons/
│   └── AuthenticationGenerator.java       # Auth test helpers
├── fixtures/
│   ├── {Aggregate}Fixtures.java           # One per aggregate (constants per state)
│   ├── CommonFixtures.java                # Shared: shared SOME_* constants
│   ├── {Subdomain}Fixtures.java           # Per-subdomain fixtures
│   └── ...
├── stubs/
│   ├── {source}/                          # One package per external source
│   │   ├── {Source}Stubs.java             # Stub container class
│   │   └── {Operation}StubDefinition.java # Individual WireMock stub
│   └── ...
└── request/
    └── Invalid{Request}Provider.java      # ArgumentsProvider for validation tests
```

---

## 6. Business Test Package Tree

Located in `{service-name}/{service-name}-app/src/business-test/java/`:

```
{service.package}/
├── BusinessTest.java                      # Base: @SpringBootTest(DEFINED_PORT) + @DirtiesContext
├── {Feature}FlowBusinessTest.java         # E2E flow tests
├── {Resource}ControllerBusinessTest.java   # Full-stack controller tests
└── common/
    ├── TestContext.java                    # Builder-based test state holder
    ├── BusinessTestHelper.java            # Static helper methods
    └── BusinessTestMapper.java            # MapStruct mapper for assertions
```

---

## 7. File Placement Decision Tree

```
Where does this new file go?

REST endpoint?
  → application/controller/{resource}/

Scheduled job?
  → application/job/

Spring config bean?
  → application/config/

Business logic (no infra deps)?
  → domain/{aggregate}/

Domain port interface?
  → domain/{aggregate}/ or domain/common/

Domain model / value object?
  → domain/{aggregate}/model/core/

Domain command or event?
  → domain/{aggregate}/model/events/

Query parameter object?
  → domain/{aggregate}/model/query/

Domain exception?
  → domain/exceptions/

State machine (optional, complex lifecycles only)?
  → domain/statemachine/

JPA entity or Spring Data repo?
  → infrastructure/db/{aggregate}/

Entity ↔ domain mapper?
  → infrastructure/db/{aggregate}/mapper/

External HTTP client adapter (e.g. an Official source such as EUR-Lex Cellar or the Federal Register API)?
  → infrastructure/client/{source}/

Request/response DTO of Answering's public API?
  → answering-api module

Event record, or the Version bundle / manifest format?
  → ingester-api module

Outbox publisher or handler (ingester)?
  → ingester: infrastructure/messaging/ (package-private, behind the domain EventPublisher port)

Kafka listener (Answering)?
  → answering: application/stream/

Test fixture constants/builders?
  → src/testFixtures/java/.../fixtures/

WireMock stub for an external source?
  → src/testFixtures/java/.../stubs/{source}/

Unit test?
  → src/test/java/ (mirrors production package)

Integration test?
  → src/integration-test/java/

Business flow test?
  → src/business-test/java/

Flyway migration?
  → src/main/resources/db/migration/V{N}__{TICKET}_{description}.sql
```

---

## 8. Naming Conventions

### File Naming

| Type | Convention | Example |
|------|-----------|---------|
| Aggregate root | `{Aggregate}.java` | `Question.java` |
| Repository port | `{Aggregate}Repository.java` | `QuestionRepository.java` |
| Command handler | `{Aggregate}CommandHandler.java` | `QuestionCommandHandler.java` |
| Creation service | `{Aggregate}CreationService.java` | `QuestionCreationService.java` |
| JPA entity | `{Aggregate}Entity.java` | `QuestionEntity.java` |
| JPA repository | `{Aggregate}JpaRepository.java` | `QuestionJpaRepository.java` |
| Repository adapter | `{Aggregate}RepositoryAdapter.java` | `QuestionRepositoryAdapter.java` |
| REST controller | `{Resource}Controller.java` | `QuestionController.java` |
| Domain event (in-process, if needed) | `{Aggregate}StateChangedEvent.java` | `QuestionStateChangedEvent.java` |
| Exception | `{Specific}Exception.java` | `QuestionNotFoundException.java` |
| Client adapter | `{Source}Adapter.java` | `EurLexAdapter.java` |
| Test fixture | `{Aggregate}Fixtures.java` | `QuestionFixtures.java` |
| WireMock stub | `{Service}Stubs.java` | `EurLexStubs.java` |

### Package Naming

- Always lowercase, singular: `domain.question.model.core`, not `domain.questions.models`
- Root: `dev.stablecoin.agent`; each deployable uses `dev.stablecoin.agent.ingester` or `dev.stablecoin.agent.answering` (written `{service.package}` in the trees above)
- Package and type names use the glossary in [CONTEXT.md](../../CONTEXT.md) (see coding-standards.md §6.5)

### Migration Naming

```
V{sequential}__{TICKET}_{description}.sql
```

`{TICKET}` is the GitHub issue number of the ticket that adds the migration, and the description is lower-case snake_case. A unit test in each deployable (`MigrationNamingTest`) fails the build on any other name.

Example: `V1__3_enable_vector_extension.sql`
