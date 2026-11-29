# Proposal

Implements #3 (E1: Local runtime and test infrastructure). Parent epic: #1 (E1: Walking skeleton).

## Why

After #2 the build compiles and tests two empty deployables, but nothing runs them: there is no database, no Kafka, no embedding server and no way to start the system. Every later E1 ticket needs this first. #5 needs the ingester's database and Kafka, #7 needs Answering's database, and E2 needs the embedding server. Building it once, with the shared Testcontainers setup and `TestUtils`, means those tickets add behaviour rather than infrastructure.

## What Changes

- **Docker Compose** at the repository root brings up the whole local system from empty volumes:
  - PostgreSQL with pgvector (the PRD §9 image): one instance with an ingester database and an Answering database, each owned by its own role. Neither role, nor `PUBLIC`, can connect to the other's database.
  - Kafka in KRaft mode with broker auto-creation of topics switched off.
  - The self-hosted embedding server with a placeholder open-weights model, reachable at a configured URL. The image and model are an assumption (design D6); E6 chooses the real model (ADR 0021).
  - Both deployables, built from the repository. Health checks gate the start order. The ingester has no application port, only a management port on the Compose network (ADR 0019).
- **Both deployables connect to their own database and run Flyway at startup.** Migrations are named `V{N}__{TICKET}_{description}.sql`. Answering's first migration enables the `vector` extension. The ingester's first migration is a baseline that creates no tables, so its integration test has a migrated schema to see before #5 adds the outbox tables.
- **Each deployable reports health.** Answering on its API port. The ingester only on its management port.
- **Spring Cloud Stream auto-configuration is excluded** in both deployables' main configuration, so it cannot break startup if it ever arrives transitively (system design §3.1).
- **Test infrastructure in each deployable's `testFixtures`:** a Testcontainers helper with a pgvector image matching the production PostgreSQL major plus a Kafka image matching Compose, a base class for full-context integration tests with static containers and `@DynamicPropertySource`, and `TestUtils` with `eqIgnoringTimestamps()` and `eqIgnoring()` (testing-standards §8 and §11). The existing application-context tests move onto the base class.
- **CI:** a new Compose smoke job. It starts from empty volumes and checks that every service reports healthy. It also checks:
  - the database isolation and the `vector` extension, which prove acceptance criteria 2 and 3 in the real runtime
  - Kafka's settings
  - that the ingester publishes no port

  It is a CI step, not a Gradle test, so `./gradlew build` never builds images or starts Compose.
- **README** at the repository root: prerequisites, `docker compose up`, `./gradlew build` and `./gradlew evaluationTest`.

## Capabilities

### New Capabilities

- `runtime/local-stack`: what `docker compose up` starts, the health checks and start order, Kafka's settings, the embedding server's URL, which ports each service exposes, and the README run instructions.
- `runtime/database-isolation`: one database and one role per deployable, and which role can connect to which database.
- `ingester/health`: what the ingester needs to start and report healthy: its configuration, migration at startup, health on a management port only, and the Spring Cloud Stream exclusion.
- `answering/health`: the same for Answering, with health on its API port.
- `answering/schema-migrations`: what Answering's migrated schema provides, starting with the `vector` extension.
- `build/test-infrastructure`: the shared Testcontainers setup for the integration and business tiers, matching the local runtime's images and Kafka settings, and the `TestUtils` argument matchers.

### Modified Capabilities

- `build/ci`: adds requirements that CI runs the Compose smoke check on every push and pull request, and what the smoke check verifies. The existing requirements are unchanged. Whether the smoke check also becomes a required merge check is an owner decision (design D11).
- `build/quality-gates`: adds the migration-naming gate.

### Deliberate additions beyond the acceptance criteria (owner to approve)

Each is cheap and guards something the ticket cares about:

- **Image drift gate:** the build fails when the test setup's PostgreSQL or Kafka image differs from Compose's. It keeps "matching the production PostgreSQL major" true over time.
- **Migration-naming gate:** the build fails on a migration not named `V{N}__{TICKET}_{description}.sql`, so the naming rule holds for every later migration.
- **Smoke: connected as the right role.** It checks that each deployable is connected to its own database as its own role, which proves Compose's settings took effect.
- **Smoke: restart.** A restart without removing volumes comes back healthy without re-running migrations.
- **Smoke: Kafka internal topics** have replication factor 1, so #7's consumer group can start on a single broker.

## Not in this change

These belong to other tickets, or would be extra scope:

- The web app and its Compose service (#9), even though the epic's Compose list includes it.
- Spring Kafka, topics, the namastack outbox and its tables (#5, #6), and `event_inbox` (#7). Kafka runs in Compose and Testcontainers, but neither deployable connects to it yet.
- JPA. Flyway needs only a JDBC data source. JPA arrives with the first entity (#5 or #7).
- The `domain`, `application` and `infrastructure` packages, ArchUnit rules, `ErrorCodes`, `GlobalExceptionHandler`, `ApiError` and `RestControllerAbstractTest` (#4).
- `BusinessTest` and WireMock: no business test exists yet.
- `EmbeddingPort` and any call to the embedding server (E2, E3), and the choice of the real embedding model (E6).
- Stage 2: managed PostgreSQL, Kafka access control and cloud deployment.

## Relies on

- ADR [0019](../../../docs/adr/0019-two-deployables-ingester-and-answering.md): two deployables, each with its own database, never calling each other. The ingester serves no API.
- ADR [0021](../../../docs/adr/0021-self-hosted-embedding-model.md): a self-hosted open-weights embedding model running as a container next to the deployables.
- ADR [0022](../../../docs/adr/0022-events-over-kafka-with-version-bundles.md): Kafka between the deployables, so Compose and the test setup include it.
- ADR [0008](../../../docs/adr/0008-hybrid-retrieval-in-postgres.md): pgvector in Answering's PostgreSQL, so the `vector` extension is enabled now.
- ADR [0011](../../../docs/adr/0011-staged-hosting-and-data-restriction.md): Stage 1 runs on Docker Compose.
- System design §1 (deployables), §2 (data ownership: one database each, neither reads the other's), §3.1 (Spring Cloud Stream quirk, Kafka transport), §5 (modules), §14 (Answer record storage: a runtime role with only `INSERT` and `SELECT` on record tables, plus a separate maintenance role) and §16 (embeddings). This change gives each deployable one role that owns, migrates and runs. That is temporary. The split §14 needs comes later: E4 adds the add-only grants for the runtime role, and E5 adds the maintenance role (`docs/plan/epics.md`). Design D2 says how this change leaves room for it.
- PRD §9: the PostgreSQL 19 and pgvector 0.8.7 image, and the Local runtime row.
- Engineering standards: `testing-standards.md` §8 (base classes, static containers, `@DynamicPropertySource`), §11 (`TestUtils`) and §12 (isolation); `project-structure.md` §2 (migration naming); `tech-stack.md` (local runtime).

No ADR is contradicted. One epic decision cannot be followed:

- Epic #1 (Local runtime) says "Answering's role may create the `vector` extension." pgvector 0.8.7 is not a trusted extension, so only a superuser can create it, and Answering's role is not one. The database setup installs it instead, and Answering's migration requires it (design D3, owner to confirm).

These standards texts disagree with the ticket, with this change or with each other:

- `engineering-decisions.md` ADR-016 says Flyway is a programmatic `@Bean` and tests use `create-drop`. `testing-standards.md` §8 uses Spring Boot's Flyway auto-configuration and `validate`. This change uses auto-configuration and updates ADR-016 (design D4, owner to confirm).
- `project-structure.md` gives the migration example `V1__SCA-12_...`, but tickets are GitHub issue numbers. This change uses `V1__3_...` and updates the example (design D5, owner to confirm).
- The `testing-standards.md` §8 snippet uses the Testcontainers 1.x generic `PostgreSQLContainer<?>`. Spring Boot 4.2 manages Testcontainers 2.0.5, so the snippet is updated to whatever API the apply step confirms. `tech-stack.md` still lists `org.testcontainers:junit-jupiter` and `spring-boot-testcontainers`, which this change doesn't use, and has no Kafka container. Both are updated.
- `project-structure.md` says the ingester "has no web API". This change adds Spring MVC to the ingester only to serve actuator on a management port (design D9). The sentence is updated to say so; the ingester still has no API.
- `engineering-decisions.md` ADR-017 exposes `health, info, loggers, metrics, prometheus` with liveness and readiness groups. This change exposes only `health`, the minimum the Compose health checks need. ADR-017 stays as the target, and the rest arrives with the observability work. ADR-017 is not changed.

## Impact

- **New files at the repository root:** `compose.yaml`, the PostgreSQL init script, the deployable image definition and its `.dockerignore`, the smoke-check script and `README.md`.
- **Both app modules:** new dependencies (JDBC, Flyway, the PostgreSQL driver, actuator, and Spring MVC for the health endpoints), `application.yml`, the first migration, new test fixtures and integration tests. Testcontainers joins the test-fixtures dependencies.
- **CI:** a new `compose-smoke` job in `.github/workflows/ci.yml`. The `build` and `evaluationTest` jobs are unchanged.
- **Local and CI prerequisites:** `./gradlew build` now needs a running Docker daemon, because the integration tier starts Testcontainers.
- **Docs updated:** PRD §9 versions table (Kafka, embedding server, placeholder model and revision, JDK and JRE base images, Testcontainers), `testing-standards.md` §8, `engineering-decisions.md` ADR-016, `project-structure.md` (the ingester's web dependency, §1 and §2), and `tech-stack.md` (the Local runtime row and the Testcontainers rows).
