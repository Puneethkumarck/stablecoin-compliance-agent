# Technology Stack Reference

> Canonical tech stack for the Stablecoin Regulation Compliance Agent: two Java/Spring Boot deployables (the ingester and Answering, [ADR 0019](../adr/0019-two-deployables-ingester-and-answering.md)) plus a React/TypeScript frontend that talks only to Answering's API.
> Agents: use this as the authoritative source for dependency versions and framework choices.

For project layout see [project-structure.md](project-structure.md). For coding rules see [coding-standards.md](coding-standards.md). For the full doc index see [README.md](README.md). Project-level decisions behind this stack: [ADR 0007](../adr/0007-own-orchestration-spring-ai-for-plumbing-only.md), [ADR 0008](../adr/0008-hybrid-retrieval-in-postgres.md), [ADR 0011](../adr/0011-staged-hosting-and-data-restriction.md), [ADR 0014](../adr/0014-java-spring-stack.md). Versions come from the PRD versions table (section 9, checked 2026-11-27); **confirm each against Maven Central / npm when setting up the build, then pin it in the version catalog.**

---

## 1. Core Runtime

| Category | Technology | Version | Notes |
|----------|-----------|---------|-------|
| Language | Java | 25 (LTS) | Use toolchain specification in Gradle. Stay on LTS (JDK 27 is non-LTS) |
| Framework | Spring Boot | 4.2.0 | `RestTemplate` is deprecated in 4.2; use `RestClient` |
| Build System | Gradle | 9.9.3 (wrapper) | Kotlin DSL (`build.gradle.kts`) with a version catalog (`gradle/libs.versions.toml`) |
| JVM | Any LTS-compatible | 25+ | Prefer SDKMAN for version management |

### Java 25 Features to Use

- `var` for local variables when type is obvious from context
- Records for domain models, value objects, domain events, commands
- Sealed interfaces for closed hierarchies (e.g., domain event types)
- Pattern matching `switch` for type-safe dispatching
- Text blocks for multi-line strings (SQL, JSON templates)
- Unnamed variables (`_`) for unused lambda/catch parameters

### Gradle Toolchain Configuration

```kotlin
java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}
```

---

## 2. Spring Ecosystem

| Category | Dependency | Purpose |
|----------|-----------|---------|
| Web | `spring-boot-starter-web` | REST APIs, embedded Tomcat |
| Validation | `spring-boot-starter-validation` | Jakarta Bean Validation |
| Data | `spring-boot-starter-data-jpa` | JPA + Hibernate |
| Security | `spring-boot-starter-security` | Authentication, authorization |
| Actuator | `spring-boot-starter-actuator` | Health, metrics, info endpoints |
| DevTools | `spring-boot-devtools` | `developmentOnly` scope |

---

## 3. AI Integration (Spring AI, plumbing only)

| Category | Technology | Version | Notes |
|----------|-----------|---------|-------|
| Model connection | Spring AI | 2.1.0 | Built for Spring Boot 4.2. Model is Claude: Anthropic API in stage 1, the operator's AWS account (Bedrock) in stage 2 |
| Anthropic SDK | Anthropic Java SDK | 3.8.0 | Pulled in through Spring AI; the version Spring AI 2.1.0 manages |
| Vector search | Spring AI pgvector vector store | (Spring AI BOM) | Meaning-based half of hybrid retrieval |

Per [ADR 0007](../adr/0007-own-orchestration-spring-ai-for-plumbing-only.md), Spring AI is used **only** for the model connection and vector search. Retrieval per Jurisdiction, as-of-date and Authority-label filtering, sentence-by-sentence claim checking, Gap handling and Cross-reference following are our own explicit, tested code. Do not use Spring AI's RAG advisors, agent/tool-calling orchestration or any other framework RAG or agent abstraction for these steps. The model sits behind a domain port so switching provider is a configuration change ([ADR 0011](../adr/0011-staged-hosting-and-data-restriction.md)).

---

## 4. Database

| Category | Technology | Version | Notes |
|----------|-----------|---------|-------|
| Primary DB | PostgreSQL | 19 | Confirmed with pgvector 0.8.7 (`pgvector/pgvector:0.8.7-pg19`) on 2026-11-28 |
| Vector search | pgvector | 0.8.7 (minimum) | Fixes an IVFFlat security issue (CVE-2026-103484) |
| Keyword search | PostgreSQL full-text search | (built in) | Keyword half of hybrid retrieval: exact terms and provision numbers |
| Migrations | Flyway | (Boot-managed) | Convention: `V{N}__{TICKET}_{description}.sql` |
| Connection Pool | HikariCP | (Boot-managed) | Default with Spring Boot |
| ORM | Hibernate 7.x | (Boot-managed) | Via Spring Data JPA |

Hybrid retrieval runs entirely in PostgreSQL, with no separate search engine or vector database ([ADR 0008](../adr/0008-hybrid-retrieval-in-postgres.md)).

---

## 5. Messaging & Events

**Messaging:** Apache Kafka through plain Spring Kafka, with the namastack transactional outbox on the ingester (project ADR [0022](../adr/0022-events-over-kafka-with-version-bundles.md)). Spring Cloud Stream is not used. Confirm the Kafka client and namastack versions for Spring Boot 4.2 on Maven Central before pinning. See the [system design](../design/system-design.md) §3 and the [ArcPay outbox reference](../reference/arcpay-events-outbox-kb.md).

---

## 6. External Communication

| Category | Technology | Notes |
|----------|-----------|-------|
| HTTP Client | Spring `RestClient` | Fetching Official sources (EUR-Lex Cellar, Federal Register API, govinfo). Wrapped in an infrastructure adapter behind a domain port |
| Serialization | Jackson 3 (3.1.x, managed by the Boot 4.2 BOM) | Default JSON mapper: Spring's auto-configured `JsonMapper` (`tools.jackson.databind.json`). Jackson 3 moved from `com.fasterxml.jackson` to `tools.jackson`; only the annotations stay in `com.fasterxml.jackson.annotation` |
| Object Mapping | MapStruct | Compile-time mapper generation |

Not adopted: OpenFeign / Spring Cloud. `RestTemplate` is forbidden (deprecated in Boot 4.2).

---

## 7. Parsing

| Category | Technology | Version | Notes |
|----------|-----------|---------|-------|
| Structured legal XML | Java XML tooling (JDK StAX/DOM/XPath, JAXB where useful) | JDK 25 | EU Formex, US USLM, Federal Register XML |
| PDF / generic documents | Apache Tika | 4.2.0 | 3.3.x is still supported if 4.x causes problems |
| PDF | Apache PDFBox | 3.0.8 | |
| Browser fetching | Playwright (Java) | 1.65.x | Later phase only, and only where allowed |

---

## 8. Code Generation & Utilities

| Category | Technology | Notes |
|----------|-----------|-------|
| Boilerplate | Lombok | `@RequiredArgsConstructor`, `@Builder`, `@Slf4j`, `@Getter` |
| Mapping | MapStruct | `@Mapper(componentModel = "spring")` |
| UUID | uuid-creator | Deterministic and time-based UUIDs |

---

## 9. Workflow Orchestration

Not adopted: no workflow engine (Temporal) in this project.

---

## 10. Testing Stack

| Category | Technology | Notes |
|----------|-----------|-------|
| Framework | JUnit Jupiter 6 (6.1.3, Boot-managed) | Via `spring-boot-starter-test` |
| Assertions | AssertJ | **Exclusive** — no JUnit assertions |
| Mocking | Mockito (BDD) | `given().willReturn()` — never `when().thenReturn()` |
| HTTP Mocking | WireMock Standalone | `org.wiremock:wiremock-standalone` |
| Architecture | ArchUnit | `com.tngtech.archunit:archunit-junit6` (Boot 4.2 manages JUnit 6) |
| Containers | Testcontainers 2 (2.0.5, Boot-managed) | `testcontainers-postgresql` with the `pgvector/pgvector:0.8.7-pg19` image, and `testcontainers-kafka` with `apache/kafka:4.4.0`: the same images as the local runtime, which `ComposeImagesTest` enforces |
| Async | Awaitility | Via `spring-boot-starter-test` |
| Test Data | Instancio | `org.instancio:instancio-junit` (optional) |

### Gradle Test Dependencies

```kotlin
dependencies {
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    // The shared Testcontainers setup lives in the test fixtures, so both test tiers get it
    testFixturesApi("org.testcontainers:testcontainers-postgresql")
    testFixturesApi("org.testcontainers:testcontainers-kafka")
    testImplementation(libs.wiremock)
    testImplementation(libs.archunit)
    testImplementation("org.assertj:assertj-core")
}
```

---

## 11. Infrastructure & Runtime

| Category | Technology | Notes |
|----------|-----------|-------|
| Local runtime | Docker Compose | Stage 1, from the root `compose.yaml`: PostgreSQL + pgvector, Kafka (single-node KRaft), the self-hosted embedding server (text-embeddings-inference with a placeholder model until E6), both deployables, and the web app (nginx serving the built app and forwarding `/answering/` to Answering, on a network shared only with Answering) |
| Hosting (stage 2) | Operator's AWS account | Claude through Bedrock; region decided at stage 2. See [ADR 0011](../adr/0011-staged-hosting-and-data-restriction.md) |
| Archive storage | Behind `ArchivePort` | Stage 1: filesystem plus scheduled sync to a versioned, object-locked bucket. Stage 2: S3 with Object Lock in compliance mode (system design §20, [ADR 0001](../adr/0001-archive-is-source-of-truth.md)) |
| Monitoring | Prometheus + Grafana | Micrometer metrics |
| Logging | SLF4J + Logback | Structured JSON logging in production |
| Tracing | OpenTelemetry | Request tracing |

---

## 12. Frontend

| Category | Technology | Version | Notes |
|----------|-----------|---------|-------|
| UI library | React | 19.3.1 | A static single-page app built with Vite, not Next.js: it has no server of its own (owner, 2026-11-29). Talks to Answering's API only, through `/answering/` on its own origin (system design §4) |
| Language | TypeScript | 6.0.3 | Not 7: `typescript-eslint` 8.74.0 supports `typescript <6.1.0` (#9) |
| Runtime and package manager | Node / npm | 26.13.1 (LTS), pinned in `web/.nvmrc` | Exact versions in `package.json`, committed lockfile, `npm ci` |
| Build and dev server | Vite / `@vitejs/plugin-react` | 8.4.0 / 6.3.0 | |
| Lint | ESLint / `typescript-eslint` / `eslint-plugin-react-hooks` | 10.16.0 / 8.74.0 / 7.1.1 | `--max-warnings 0` |
| Tests | Vitest / Testing Library / jsdom | 5.1.2 / 16.3.3 (react), 10.4.2 (dom) / 31.0.1 | Component tests |
| Web server (local) | nginx | 1.30.8 (`nginx:1.30.8-alpine`) | Serves the build and forwards `/answering/` to `ANSWERING_BASE_URL` |

---

## 13. Version Management

### Gradle Version Catalog (required)

The catalog in `gradle/libs.versions.toml` is the source of truth. At the time of writing it reads:

```toml
# gradle/libs.versions.toml
# Every version is confirmed on Maven Central or the Gradle Plugin Portal (2026-11-28) and recorded in PRD §9.
# Libraries managed by the Spring Boot BOM (JUnit, AssertJ, Mockito, Lombok, Testcontainers, Flyway, Kafka)
# take their versions from spring-boot and are not repeated here.
# The foojay toolchain resolver (1.0.0) is pinned in settings.gradle.kts, because settings plugins cannot read the catalog.

[versions]
spring-boot = "4.2.0"
spring-dependency-management = "1.1.7"
spring-ai = "2.1.0"
spotless = "8.12.0"
palantir-java-format = "2.103.0"
jacoco = "0.8.16"
mapstruct = "1.6.3"
wiremock = "3.13.2"
archunit = "1.5.1"

[libraries]
# Gradle plugins, used as dependencies of build-logic
spring-boot-gradle-plugin = { module = "org.springframework.boot:spring-boot-gradle-plugin", version.ref = "spring-boot" }
spring-dependency-management-plugin = { module = "io.spring.gradle:dependency-management-plugin", version.ref = "spring-dependency-management" }
spotless-gradle-plugin = { module = "com.diffplug.spotless:spotless-plugin-gradle", version.ref = "spotless" }

# BOMs
spring-boot-dependencies = { module = "org.springframework.boot:spring-boot-dependencies", version.ref = "spring-boot" }
spring-ai-bom = { module = "org.springframework.ai:spring-ai-bom", version.ref = "spring-ai" }

# Libraries
mapstruct = { module = "org.mapstruct:mapstruct", version.ref = "mapstruct" }
mapstruct-processor = { module = "org.mapstruct:mapstruct-processor", version.ref = "mapstruct" }
wiremock = { module = "org.wiremock:wiremock-standalone", version.ref = "wiremock" }
archunit = { module = "com.tngtech.archunit:archunit-junit6", version.ref = "archunit" }
```

Tika (4.2.0) and PDFBox (3.0.8) join the catalog when E2 first uses them, after they are confirmed. Lombok, Testcontainers and the other Boot-managed libraries take their versions from the Spring Boot BOM. The PRD §9 checks for pgvector 0.8.7 on PostgreSQL 19 and for the Spring AI 2.1 starters on Boot 4.2 passed on 2026-11-28. Bedrock is checked in Stage 2.

### SDKMAN for Java Version

```bash
sdk install java 25-zulu
sdk use java 25-zulu
```

---

## 14. Dependency Rules

1. **No framework RAG or agent abstractions** — Spring AI only for the model connection and vector search ([ADR 0007](../adr/0007-own-orchestration-spring-ai-for-plumbing-only.md))
2. **No RestTemplate** (deprecated in Boot 4.2) and no OpenFeign — use `RestClient` wrapped in an infrastructure adapter
3. **No manual JSON serialization** — use Jackson 3 through Spring's auto-configured `JsonMapper`, injected, never created with `new`
4. **No manual field mapping** — use MapStruct for all layer-boundary conversions
5. **No `@Autowired`** — use `@RequiredArgsConstructor` with `private final` fields
6. **No JUnit assertions** — use AssertJ exclusively
7. **No `when().thenReturn()`** — use BDDMockito `given().willReturn()`
