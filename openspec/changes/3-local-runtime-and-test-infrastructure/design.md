# Design

## Context

See proposal.md for why. After #2 the starting point is:

- Both app modules depend only on `spring-boot-starter`, have no `application.yml`, and each has one `*ApplicationIT` with a bare `@SpringBootTest`.
- `sca.spring-boot-deployable` gives each deployable `testFixtures` (with AssertJ and Mockito) and the `integrationTest` and `businessTest` suites. Both suites already depend on the module's test fixtures.
- CI has a `build` job (`./gradlew build`) and a separate `evaluationTest` workflow.
- The Spring Boot 4.2 BOM manages Testcontainers 2.0.5, Flyway 12.11.0 and Kafka client 4.4.0 (PRD §9).

These facts were checked while planning, on 2026-11-28:

- `pgvector/pgvector:0.8.7-pg19`'s `vector.control` has no `trusted = true`. Only a superuser can run `CREATE EXTENSION vector`.
- `apache/kafka:4.4.0` exists on Docker Hub for amd64 and arm64, and matches the Boot-managed client.
- `eclipse-temurin:25-jre` is Ubuntu 24.04 and contains neither `curl` nor `wget`.
- The Hugging Face text-embeddings-inference CPU image lists only an amd64 manifest under the tags checked.

## Goals / Non-Goals

**Goals:**
- One command, `docker compose up`, starts the whole system healthy from a fresh clone, on macOS (arm64, OrbStack) and on the CI runner (ubuntu, amd64).
- The test setup and Compose cannot drift apart on the PostgreSQL and Kafka images.
- Each deployable gets only the dependencies this ticket uses.

**Non-Goals:**
- Production-grade images (multi-arch publishing, SBOMs, a registry). The images exist only for local runs and the smoke check.
- Any use of Kafka or the embedding server from code. They are running and configured, and nothing calls them yet.
- Hot reload or a developer profile that runs the deployables outside Compose. Running from the IDE works through the host-side defaults (D8), but it is not specified.

## Decisions

### D1. Compose file at the repository root, all services in one file

`compose.yaml` at the root holds five services: `postgres`, `kafka`, `embedding`, `ingester` and `answering`. It uses named volumes for PostgreSQL data, Kafka data and the embedding model cache. Host ports are bound to `127.0.0.1` only: PostgreSQL 5432, Kafka's host listener 9094, the embedding server 8090 and Answering 8080. The ingester uses `expose`, not `ports`.

**Kafka.** The `apache/kafka` image uses its built-in single-node `server.properties` only when no `KAFKA_*` variable is set. Since we set listeners, we set the full single-node KRaft configuration:

- `KAFKA_NODE_ID`, `KAFKA_PROCESS_ROLES=broker,controller`, `KAFKA_CONTROLLER_QUORUM_VOTERS` and `KAFKA_CONTROLLER_LISTENER_NAMES`
- the listeners, advertised listeners and listener security map (internal `kafka:9092`, host `localhost:9094`)
- `KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR=1`, `KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR=1` and `KAFKA_TRANSACTION_STATE_LOG_MIN_ISR=1`
- `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`

The health check calls `/opt/kafka/bin/kafka-broker-api-versions.sh` by its full path, because the scripts are not on `PATH`.

*Why:* `docker compose up` with no `-f` must work, as the README promises. Binding to loopback keeps a developer's database off the local network. *Alternative:* separate infrastructure and application files. Rejected, because the ticket asks for one command.

### D2. Database isolation from a PostgreSQL init script

A shell script mounted into `/docker-entrypoint-initdb.d/` runs once on an empty volume as the image's superuser. It:

- creates the login roles `ingester` and `answering`, neither a superuser, with passwords from environment variables
- creates the databases `ingester` and `answering`, each owned by its role
- runs `REVOKE ALL ON DATABASE … FROM PUBLIC` on both. Only the owner, plus the superuser for administration, can then connect.
- creates the `vector` extension in the `answering` database (see D3)

**Health check.** The image runs the init scripts on a temporary server that listens only on the Unix socket (`listen_addresses=''`). A plain `pg_isready` over the socket can therefore report ready while the script is still running. The health check instead uses TCP (`pg_isready -h 127.0.0.1 -U answering -d answering`), which answers only once the init script has finished and the real server is up. `pg_isready` doesn't authenticate, so the user and database flags don't add a check; TCP is the gate (found at apply, by probing with a slow init script).

**Roles are temporary in shape.** Each deployable's role owns its database, runs Flyway and serves the running application. System design §14 later needs Answering's runtime role to hold only `INSERT` and `SELECT` on the Answer record tables, plus a separate maintenance role. E4 adds the add-only grants and E5 adds the maintenance role. They will need a migration role, an owner, separate from the runtime role. The role names here (`ingester`, `answering`) are kept as the *runtime* login names, so the smoke check's isolation and `pg_stat_activity` checks stay valid after that split. Only the owner and Flyway user change.

The passwords have defaults in `compose.yaml` (`${ANSWERING_DB_PASSWORD:-answering}` and so on), so no `.env` file is needed. `.gitignore` ignores `.env.*`, so a committed `.env.example` would silently go untracked.

*Why:* this is the image's own mechanism for first-start setup, and it needs no extra container.

### D3. The `vector` extension: pre-installed by the init script, required by the migration — **owner to confirm**

Epic #1 says "Answering's role may create the `vector` extension." That isn't possible: pgvector is not a trusted extension, so Answering's non-superuser role cannot create it. This decision departs from the epic for that reason. The init script therefore creates it, as superuser, in the `answering` database. Answering's migration `V1__3_enable_vector_extension.sql` runs `CREATE EXTENSION IF NOT EXISTS vector`:

- In Compose it is a no-op that confirms the extension is there.
- In Testcontainers, where the test user is a superuser, it creates the extension.
- In a database where nobody pre-installed it, it fails with a clear error, rather than letting Answering start without vector support.

*Alternatives:* make Answering's role a superuser (rejected: that defeats D2); run Flyway as a separate migration role with more rights (rejected for Stage 1: an extra secret and role for one statement); keep the extension only in the init script with no migration (rejected: the ticket says Answering's first migration enables it). Stage 2's managed PostgreSQL has its own way to allow `vector` for an admin role. That is left to Stage 2.

### D4. Flyway through Spring Boot auto-configuration; ADR-016 updated — **owner to confirm**

Each deployable adds `spring-boot-starter-flyway`. In Boot 4, Flyway's auto-configuration lives in its own module, and `flyway-core` alone no longer triggers it; the apply step confirms this. It also adds `flyway-database-postgresql`, `spring-boot-starter-jdbc` and the PostgreSQL driver. There is no JPA yet, so the "no ORM schema generation" rule holds trivially; `ddl-auto: validate` arrives with JPA.

`engineering-decisions.md` ADR-016 says Flyway is a programmatic `@Bean(initMethod = "migrate")` and that tests use `create-drop`. `testing-standards.md` §8 uses auto-configured Flyway and `validate`. Each deployable has one database and one schema, so the stated reason for the programmatic bean, per-schema isolation, does not apply. Auto-configuration does **not** guarantee that Flyway runs before every bean that touches the data source. It orders Flyway only before beans Spring Boot knows depend on database initialization, such as JPA and `JdbcTemplate`. The ArcPay reference §8 records namastack's instance registry starting before Flyway. #5 must therefore add explicit ordering, with `@DependsOnDatabaseInitialization` or a `dependsOn` on the outbox beans, and test it. This change updates the two ADR-016 rows to auto-configuration and `validate`.

### D5. Migration naming uses the GitHub issue number — **owner to confirm**

`V{N}__{TICKET}_{description}.sql` with `{TICKET}` as the bare issue number, so `V1__3_enable_vector_extension.sql` and `V1__3_baseline.sql`. `project-structure.md` shows `V1__SCA-12_…`, which looks like a key from an issue tracker the project doesn't use. The example is updated. Flyway reads `3_enable_vector_extension` as the description "3 enable vector extension", which is harmless.

### D6. Embedding server: text-embeddings-inference with a small placeholder model — **assumption, owner to confirm**

- **Image:** Hugging Face text-embeddings-inference (TEI), CPU build, pinned to the latest stable tag found on the registry during apply.
- **Placeholder model:** `BAAI/bge-small-en-v1.5` (about 130 MB, 384 dimensions), pinned to a Hugging Face revision (commit) so runs are reproducible, as ADR 0021 pins `(model, version)`. The model id and revision are environment variables with defaults in `compose.yaml`. The model is downloaded into a named volume on first start.
- **Health check:** TEI's `/health` endpoint. It reports healthy only once the model is loaded. The `start_period` is long enough for a cold download on CI.
- **Configured URL:** both deployables get `sca.embedding.base-url` (env `EMBEDDING_BASE_URL`, Compose value `http://embedding:80`). Nothing reads it until E2 and E3 add `EmbeddingPort`.

*Why TEI:* it is purpose-built for open-weights embedding models, takes any Hugging Face model by id (so E6 can switch models through configuration, as ADR 0021 needs), and has a health endpoint.

**Risk:** the planning check found only an amd64 manifest. OrbStack runs amd64 images under Rosetta on Apple Silicon, so this is expected to work, more slowly. The apply step confirms that the image starts and embeds under OrbStack, and that its health-check command exists in the image. If it can't, the fallback is Ollama (`ollama/ollama`, multi-arch) with `nomic-embed-text`, pulled by the service's own startup command, so the health check (the model is listed) covers it. A one-shot init service is avoided because it has no health check and would fail the smoke rule in D11. Either way, the choice is recorded in PRD §9 as a placeholder.

### D7. Deployable images built by Compose from one multi-stage Dockerfile

One `docker/app.Dockerfile` with a build argument naming the module.

- **Build stage:** `eclipse-temurin:25-jdk`. It runs `./gradlew :<module>:bootJar` with the repository as context. A root `.dockerignore` excludes `**/build`, `**/.gradle`, `.git`, `**/node_modules` and `prototypes` (its patterns are root-relative, so nested folders need `**/`).
- **Runtime stage:** `eclipse-temurin:25-jre` with `curl` installed for the health check, since the image has neither `curl` nor `wget`, running as a non-root user.

`compose.yaml` declares `build:` for both deployables, so `docker compose up` builds them when no image exists yet. The README also gives `docker compose up --build` for rebuilding after a code change.

*Why:* a fresh clone needs only Docker to run the system, and `./gradlew build` never builds images, because the image build lives in Compose, not Gradle. *Alternative:* Spring Boot's `bootBuildImage`. Rejected, because it needs Gradle on the host before `docker compose up`, and it makes the Gradle build own image building.

### D8. Configuration with host defaults and Compose overrides

Each deployable gets a `src/main/resources/application.yml` holding:

- the data source URL, username and password (`${DB_URL:jdbc:postgresql://localhost:5432/<db>}` and so on)
- `spring.kafka.bootstrap-servers` (`${KAFKA_BOOTSTRAP_SERVERS:localhost:9094}`)
- `sca.embedding.base-url`
- the actuator settings
- the Spring Cloud Stream exclusion (D10)

Compose sets the environment variables to the in-network addresses. The Kafka property has no effect until Spring Kafka arrives in #5; it is set now so the configured addresses are in one place.

### D9. Health endpoints: Spring MVC plus actuator; the ingester on a management port only — **owner to confirm the ingester's web dependency**

Both deployables add `spring-boot-starter-actuator` and `spring-boot-starter-webmvc`. Actuator's HTTP endpoints need a web server, and the epic's ingester dependency list (actuator, JPA, Flyway, Kafka, namastack) has none, so this adds one.

- **Exposure:** only `health`, in both deployables. `engineering-decisions.md` ADR-017 aims for `health, info, loggers, metrics, prometheus` with liveness and readiness groups. This change takes only what the Compose health checks need, and leaves ADR-017 as the target (disclosed in the proposal).
- **Answering:** health is served on its API port, 8080.
- **Ingester:** `server.port: -1` and `management.server.port: 8081`. Spring Boot then starts no application connector, and runs a separate management server on 8081. The apply step verifies on Boot 4.2 that nothing listens on an application port. If Boot 4.2 can't run the management server without an application connector, apply stops. The spec ("accepts no connections on an application port") is then revisited through `/openspec-update-change`, rather than quietly opening an internal port. #4's ArchUnit rule forbidding `@RestController` in the ingester still holds, because the management server serves only actuator.

Health includes the data source indicator by default, so a deployable reports down when its database is down. Components are not shown (`show-components` stays at its default), so the endpoint returns only the overall status; tests and the smoke check assert that status.

**How "no application port" is tested.** `@SpringBootTest(webEnvironment = RANDOM_PORT)` injects `server.port=0`, which would override the ingester's `-1`. So the ingester's copy of the base class uses `DEFINED_PORT`, keeping `server.port: -1`, and its test profile sets `management.server.port: 0` so the management server takes a free port (read with `@LocalManagementPort`). The health tests call the endpoint with a plain `RestClient` built against the port from `@LocalServerPort` or `@LocalManagementPort`. Spring Boot 4 no longer provides `TestRestTemplate` to `@SpringBootTest` without the separate `spring-boot-resttestclient` module, and the port annotations' packages moved; task 1.1 confirms both. The integration test asserts health on the management port. That no application port listens is proved in the running container by the smoke check (D11): a request to `localhost:8080` inside the ingester container is refused.

*Alternative:* no HTTP in the ingester, with a Compose health check that reads a file the app writes. Rejected: it is non-standard and unobservable to future monitoring, and `engineering-decisions.md` ADR-017 (observability) needs actuator metrics on the ingester anyway.

### D10. Spring Cloud Stream exclusion in each deployable's main `application.yml`

`spring.autoconfigure.exclude` lists the five auto-configurations from the ArcPay reference §8:

- `BindingServiceConfiguration`
- `FunctionConfiguration`
- `BindersHealthIndicatorAutoConfiguration`
- `BindingsEndpointAutoConfiguration`
- `ChannelsEndpointAutoConfiguration`

They go in the main configuration, so every profile and Compose get them, not only test profiles as in ArcPay. Spring Boot rejects an excluded name only when the class is present and isn't an auto-configuration, so absent classes are harmless. The `*ApplicationIT` startup proves that.

**Test:** an integration test in each deployable reads the effective exclusions from the started context and asserts that they *contain* the five names, so adding another exclusion later doesn't break it. A test that puts Spring Cloud Stream on a test classpath would need a Spring Cloud release train pinned for Boot 4.2 just for this check. That is rejected as scope beyond the ticket; the AC says "if it arrives".

### D11. CI: a separate `compose-smoke` job — **owner to decide whether it is a required check**

A new job, `compose-smoke` (stable name), in `ci.yml`, runs on push and pull request in parallel with `build`. It runs `scripts/compose-smoke.sh`, which also works locally. The script:

1. Runs `docker compose down -v` first, to guarantee empty volumes.
2. Fails if any service in `docker compose config --format json` lacks a `healthcheck`, because `up --wait` treats a service with no health check as ready.
3. Runs `docker compose up -d --build --wait --wait-timeout <limit>`.
4. Checks that every container's health is `healthy`.
5. Checks the runtime guarantees from the `build/ci` spec:
   - Each role connects to its own database and is refused by the other's, using `psql` inside the `postgres` container over TCP with the correct password, so a refusal can only be a privilege refusal.
   - `pg_extension` in `answering` holds `vector`.
   - The broker's `auto.create.topics.enable` is `false`, and `offsets.topic.replication.factor` and `transaction.state.log.replication.factor` are `1`, read with `/opt/kafka/bin/kafka-configs.sh --describe --all`.
   - The ingester's container has no published ports. For an exposed but unpublished port, `docker compose port ingester 8081` prints `invalid IP:0` and exits 0 on Compose v5 (found at apply), and exits non-zero on others; the script passes either, and also reads the container's port bindings with `docker inspect`.
   - Each deployable container's environment holds `EMBEDDING_BASE_URL` pointing at the `embedding` service.
   - The ingester's health is reachable from the `answering` container over the Compose network, and a request to `localhost:8080` inside the ingester container is refused.
   - `pg_stat_activity` shows the ingester's connections in `ingester` as role `ingester`, and Answering's in `answering` as role `answering`. This proves that Compose's overrides took effect.
6. **Restart:** counts each database's `flyway_schema_history` rows, runs `docker compose down` without `-v` and then `up --wait`, and checks that every service is healthy again with unchanged row counts.
7. On failure, prints `docker compose logs` for every service. It always ends with `down -v`.

The restart, role and Kafka internal-topic checks go beyond the acceptance criteria. They are listed as deliberate additions in the proposal. A check that the deployables go unhealthy when PostgreSQL stops was considered and cut: connection-pool timeouts would make it slow and flaky.

`dev-flow.md` step 6 says CI must pass "the Compose smoke check", which implies a required check. The `build/ci` spec's merge requirement is not changed here, because required checks need repository settings the owner controls, and the learnings record that branch protection is unavailable on the private repository. If the owner wants it required, the merge requirement is amended through `/openspec-update-change`.

### D12. Test fixtures: one copy per deployable, Testcontainers dependencies in the convention plugin — **owner to confirm**

Each deployable gets its own `TestContainerSupport`, `FullContextIntegrationTest` and `TestUtils` under its root package in `src/testFixtures/java`, as testing-standards §8 and §11 show ("every service must have `TestUtils`"). There is no shared domain module, and a new test-support module would need new module rules for three small classes. The cost is a duplicate of about 100 lines. If it grows, a `test-support` module can come later.

The Testcontainers artifacts are declared in each app module's `build.gradle.kts` as `testFixturesApi`, next to the other dependencies this change adds there: `testcontainers-postgresql` and `testcontainers-kafka` (Testcontainers 2 artifact names, confirmed at apply), plus `spring-boot-starter-test`. `testcontainers-junit-jupiter` is not needed, because the containers start from a static initializer, not the JUnit extension. Keeping them out of `sca.spring-boot-deployable` leaves build-logic unchanged. Its TestKit fixture builds apply that plugin, and none of its functional tests (`ConventionsSmokeTest`, `TestTiersTest` and the rest) assert the deployable's dependency list, so they do not change. `IngesterRootPackageTest` and `AnsweringRootPackageTest` import only main classes, so the new fixtures don't affect them.

### D13. Shared containers: PostgreSQL and Kafka, both started once per JVM

`FullContextIntegrationTest`:

- is `@SpringBootTest` with `@ActiveProfiles("test")`, using `RANDOM_PORT` in Answering and `DEFINED_PORT` in the ingester (D9)
- starts the pgvector PostgreSQL container and the Kafka container in a static initializer, through `TestContainerSupport.startAll`
- registers the data source and `spring.kafka.bootstrap-servers` through `@DynamicPropertySource`
- gets its Kafka container from `TestContainerSupport.kafka()`, which sets `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`. Kafka's default is `true`, which would let #5's "the ingester creates its topic" pass without the topic ever being created. An integration test reads the setting from the running container with `kafka-configs.sh`.

Both containers start for every full-context test, even though nothing uses Kafka until #5. Starting them once per JVM costs a few seconds, and it avoids a second base class that #5 and #7 would immediately need to merge.

**Image constants and drift check.** The image names are `public static final` constants in `TestContainerSupport`. A unit test in each deployable reads the root `compose.yaml` and compares its `postgres` and `kafka` images with the constants, as one recursive comparison of an expected object. That gives the "mismatch fails the build" behaviour in the `build/test-infrastructure` spec. It uses the YAML parser already on the test classpath through Spring Boot (SnakeYAML). `compose.yaml` is declared as an input of each app module's `test` task. Otherwise Gradle would report `test` UP-TO-DATE after a change to `compose.yaml` alone, and the drift would pass unnoticed.

**Migration naming check.** A unit test in each deployable lists `db/migration` and fails on any file that does not match `V\d+__\d+_[a-z0-9_]+\.sql`. That enforces D5 for every later migration, not only this change's.

**Test profile.** `application-test.yml` lives in `src/testFixtures/resources`, so both test tiers get it. It caps the Hikari pool (ArcPay reference §8 note). The ingester's copy also sets `management.server.port: 0` (D9). testing-standards §8 shows it under `src/integration-test/resources` and `project-structure.md` §2 under `main/resources`. Both docs are updated to the fixtures location, which serves both tiers.

### D14. The ingester's baseline migration

`V1__3_baseline.sql` holds only a SQL comment saying the schema is owned by Flyway and that the first tables arrive with #5. It creates no tables, and pulling the outbox tables forward from #5 was rejected. This is an implementation detail, not a living-spec requirement: once #5 adds tables, "a baseline exists" stops saying anything. The integration tests in both deployables assert only the version 1 row of the schema history (version, description, success) and, in Answering, the `vector` extension with its version (`extversion` = 0.8.7). They don't assert the whole history or an empty schema, so #5 and #7 add migrations without rewriting them. The apply step confirms that Flyway 12 accepts a comment-only script; if it doesn't, the script becomes `SELECT 1;`.

## Risks / Trade-offs

- **[The TEI image is amd64-only, and slow under emulation on Apple Silicon]** → It is verified during apply, with the Ollama fallback in D6. CI runs on amd64 natively.
- **[A cold model download makes the first `docker compose up` and every CI smoke run slow, or flaky on network hiccups]** → The placeholder model is small, and the smoke wait limit is generous (10 minutes). Caching the model volume between CI runs is not done, because the smoke check must start from empty volumes.
- **[Building the deployable images inside Docker downloads Gradle and the dependencies on every CI smoke run]** → Accepted for now. A BuildKit cache mount for `~/.gradle` cuts local rebuilds.
- **[`./gradlew build` now needs Docker]** → This follows from the testing standards (Testcontainers, no H2). The README says so, and the CI runner has Docker.
- **[The `vector` extension in Compose comes from the init script, not the migration]** → The migration still fails loudly where the extension is missing, and the smoke check asserts it is present. D3 records why.
- **[`server.port: -1` with a separate management port behaves differently on Boot 4.2 than expected]** → It is verified during apply (D9). If it fails, apply stops and the spec is revisited; no port is opened quietly.
- **[Duplicated fixtures drift between the two deployables]** → They are small and copied once. The image drift test (D13) covers the part that matters.

## Migration Plan

Nothing is deployed yet, so there is no rollback concern. A developer who ran an earlier local setup has no volumes from this project. If the init script changes later, `docker compose down -v` re-runs it. The README says so.

## Open Questions

- The exact TEI tag, the `start_period` and the smoke wait limit are settled by measurement during apply. They change no spec.
