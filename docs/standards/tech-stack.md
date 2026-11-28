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
| Build System | Gradle | 8.x+ | Kotlin DSL (`build.gradle.kts`) with a version catalog (`gradle/libs.versions.toml`) |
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
| Anthropic SDK | Anthropic Java SDK | 3.14.x | Pulled in through Spring AI; pin to whatever Spring AI 2.1 manages |
| Vector search | Spring AI pgvector vector store | (Spring AI BOM) | Meaning-based half of hybrid retrieval |

Per [ADR 0007](../adr/0007-own-orchestration-spring-ai-for-plumbing-only.md), Spring AI is used **only** for the model connection and vector search. Retrieval per Jurisdiction, as-of-date and Authority-label filtering, sentence-by-sentence claim checking, Gap handling and Cross-reference following are our own explicit, tested code. Do not use Spring AI's RAG advisors, agent/tool-calling orchestration or any other framework RAG or agent abstraction for these steps. The model sits behind a domain port so switching provider is a configuration change ([ADR 0011](../adr/0011-staged-hosting-and-data-restriction.md)).

---

## 4. Database

| Category | Technology | Version | Notes |
|----------|-----------|---------|-------|
| Primary DB | PostgreSQL | 19 | Brand new; confirm pgvector supports it, fall back to 18 if not |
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
| Serialization | Jackson | Default JSON mapper |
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
| Framework | JUnit 5 (Jupiter) | Via `spring-boot-starter-test` |
| Assertions | AssertJ | **Exclusive** — no JUnit assertions |
| Mocking | Mockito (BDD) | `given().willReturn()` — never `when().thenReturn()` |
| HTTP Mocking | WireMock Standalone | `org.wiremock:wiremock-standalone` |
| Architecture | ArchUnit | `com.tngtech.archunit:archunit-junit5` |
| Containers | Testcontainers | PostgreSQL with pgvector (e.g. a `pgvector/pgvector` image matching the production PostgreSQL major) |
| Async | Awaitility | Via `spring-boot-starter-test` |
| Test Data | Instancio | `org.instancio:instancio-junit` (optional) |

### Gradle Test Dependencies

```kotlin
dependencies {
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation(libs.wiremock)
    testImplementation(libs.archunit)
    testImplementation("org.assertj:assertj-core")
}
```

---

## 11. Infrastructure & Runtime

| Category | Technology | Notes |
|----------|-----------|-------|
| Local runtime | Docker Compose | Stage 1: backend, PostgreSQL + pgvector, frontend on a local machine |
| Hosting (stage 2) | Operator's AWS account | Claude through Bedrock; region decided at stage 2. See [ADR 0011](../adr/0011-staged-hosting-and-data-restriction.md) |
| Archive storage | Behind `ArchivePort` | Stage 1: filesystem plus scheduled sync to a versioned, object-locked bucket. Stage 2: S3 with Object Lock in compliance mode (system design §20, [ADR 0001](../adr/0001-archive-is-source-of-truth.md)) |
| Monitoring | Prometheus + Grafana | Micrometer metrics |
| Logging | SLF4J + Logback | Structured JSON logging in production |
| Tracing | OpenTelemetry | Request tracing |

---

## 12. Frontend

| Category | Technology | Version | Notes |
|----------|-----------|---------|-------|
| UI library | React | 19.3.x | Talks to the backend API only; the backend is API-first |
| Language | TypeScript | 6.0 | TypeScript 7 (Go compiler) not confirmed released |

---

## 13. Version Management

### Gradle Version Catalog (required)

```toml
# gradle/libs.versions.toml
# Versions below that are not in the PRD table are placeholders: confirm against Maven Central before pinning.
[versions]
spring-boot = "4.2.0"
spring-ai = "2.1.0"
tika = "4.2.0"
pdfbox = "3.0.8"
mapstruct = "1.6.3"
lombok = "1.18.36"
wiremock = "3.10.0"
archunit = "1.3.0"

[libraries]
spring-ai-bom = { module = "org.springframework.ai:spring-ai-bom", version.ref = "spring-ai" }
tika-core = { module = "org.apache.tika:tika-core", version.ref = "tika" }
pdfbox = { module = "org.apache.pdfbox:pdfbox", version.ref = "pdfbox" }
mapstruct = { module = "org.mapstruct:mapstruct", version.ref = "mapstruct" }
mapstruct-processor = { module = "org.mapstruct:mapstruct-processor", version.ref = "mapstruct" }
wiremock = { module = "org.wiremock:wiremock-standalone", version.ref = "wiremock" }
archunit = { module = "com.tngtech.archunit:archunit-junit5", version.ref = "archunit" }
```

Before building, verify: Spring AI 2.1 and Anthropic Java SDK 3.x support for the Anthropic API, Bedrock and pgvector; pgvector 0.8.7 support for PostgreSQL 19.

### SDKMAN for Java Version

```bash
sdk install java 25-zulu
sdk use java 25-zulu
```

---

## 14. Dependency Rules

1. **No framework RAG or agent abstractions** — Spring AI only for the model connection and vector search ([ADR 0007](../adr/0007-own-orchestration-spring-ai-for-plumbing-only.md))
2. **No RestTemplate** (deprecated in Boot 4.2) and no OpenFeign — use `RestClient` wrapped in an infrastructure adapter
3. **No manual JSON serialization** — use Jackson via Spring's auto-configured ObjectMapper
4. **No manual field mapping** — use MapStruct for all layer-boundary conversions
5. **No `@Autowired`** — use `@RequiredArgsConstructor` with `private final` fields
6. **No JUnit assertions** — use AssertJ exclusively
7. **No `when().thenReturn()`** — use BDDMockito `given().willReturn()`
