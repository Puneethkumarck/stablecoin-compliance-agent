# Tasks

Work on `feature/3-local-runtime-and-test-infrastructure`. Docker (OrbStack) must be running: check with `docker info`, start with `orb start`.

## 1. Confirm versions and images

- [x] 1.1 Confirm the Testcontainers 2.0.5 artifact names and container classes (`testcontainers-postgresql` and `testcontainers-kafka`; `org.testcontainers.postgresql.PostgreSQLContainer` and `org.testcontainers.kafka.KafkaContainer`); whether `spring-boot-starter-flyway` is needed for Flyway auto-configuration on Boot 4.2; and the Boot 4.2 packages of `@LocalServerPort` and `@LocalManagementPort` (the health tests use a plain `RestClient`, not `TestRestTemplate`, D9), from `spring-boot-dependencies-4.2.0.pom` and Maven Central. Verify by resolving them with `./gradlew :answering:answering-app:dependencies` after group 3.
- [x] 1.2 Pick and pin the TEI CPU image tag and the placeholder model's Hugging Face revision, and check the image's manifests and its health-check command (D6). Verify by running it under OrbStack with `BAAI/bge-small-en-v1.5`, waiting for `/health`, and posting one text to `/embed`. If it doesn't work, switch to the Ollama fallback in D6 and note it in design.md.
- [x] 1.3 Record the Kafka image (`apache/kafka:4.4.0`), the embedding image and placeholder model with its revision (marked as a placeholder until E6), `eclipse-temurin:25-jdk`/`25-jre` and the Testcontainers artifacts in the PRD §9 versions table. Verify the table renders and each entry names where it was confirmed.

## 2. PostgreSQL with isolated databases

- [x] 2.1 Write the init script (D2, D3): roles `ingester` and `answering`, not superusers; databases owned by them; `REVOKE ALL … FROM PUBLIC`; and `CREATE EXTENSION vector` in `answering`. Add the `postgres` service to `compose.yaml` with `pgvector/pgvector:0.8.7-pg19`, a named volume, a TCP health check as `answering` against the `answering` database (`pg_isready -h 127.0.0.1 -U answering -d answering`, D2), and `127.0.0.1:5432`. Verify by hand on empty volumes:
  - The service stays `starting` until the init script has finished (`docker compose ps` while it runs).
  - Each role connects to its own database over TCP and is refused by the other's with "permission denied".
  - `\l` shows no `PUBLIC` connect privilege.

## 3. Deployables migrate and report health

- [x] 3.1 Add the dependencies to both app modules: `spring-boot-starter-webmvc`, `spring-boot-starter-actuator`, `spring-boot-starter-jdbc`, Flyway (per 1.1), `flyway-database-postgresql` and the PostgreSQL driver at runtime. Add the Testcontainers fixture dependencies to each app module's `build.gradle.kts`, not to build-logic (D12). Verify with `./gradlew :ingester:ingester-app:dependencies --configuration runtimeClasspath` and `--configuration testFixturesRuntimeClasspath`.
- [x] 3.2 Write `TestContainerSupport` (image constants, `postgres()`, `kafka()`, `startAll`, and the property registration methods), `FullContextIntegrationTest` (D13: `RANDOM_PORT` in Answering, `DEFINED_PORT` in the ingester) and `application-test.yml` (Hikari cap; the ingester's also sets `management.server.port: 0`) in `src/testFixtures` of each deployable. Verify by compiling the `integrationTest` sources of both deployables.
- [x] 3.3 Integration-test first: in each deployable, move `*ApplicationIT` onto `FullContextIntegrationTest`, and add a schema-migration test. In Answering, the schema history's version 1 row (version, description, success) and the `vector` row in `pg_extension` with `extversion` 0.8.7. In the ingester, the version 1 baseline row. Assert only those rows, not the whole history (D14), with one expected object and a recursive comparison. Verify the new tests fail before the migrations exist.
- [x] 3.4 Add `V1__3_enable_vector_extension.sql` (Answering) and `V1__3_baseline.sql` (ingester) (D3, D5, D14), plus each deployable's `application.yml`: data source, Kafka and embedding URLs with host defaults (D8), and the actuator exposure. For the ingester, `server.port: -1` and `management.server.port: 8081` (D9). Verify `./gradlew integrationTest` passes for both deployables.
- [x] 3.5 Integration test: the health endpoint, called with a plain `RestClient`, reports `UP`. In Answering, on the server port (`@LocalServerPort`). In the ingester, on the management port (`@LocalManagementPort`). Verify `./gradlew integrationTest` passes. Run the ingester's boot jar locally against the Compose database and confirm on Boot 4.2 that `server.port: -1` opens no application port (`lsof -iTCP -sTCP:LISTEN -P` shows only the management port). If it doesn't, stop and revisit the spec through `/openspec-update-change` (D9). Don't open an internal port.
- [x] 3.6 Integration test first, then config: the effective `spring.autoconfigure.exclude` of each started context contains the five Spring Cloud Stream auto-configurations (D10). Then add the exclusion to both `application.yml` files. Verify the test fails before the config change and passes after, and that the `*ApplicationIT` tests still start.
- [x] 3.7 Unit test, in each deployable (the `build/quality-gates` naming gate): every file under `db/migration` matches `V\d+__\d+_[a-z0-9_]+\.sql`, and the failure names the file (D13). Verify it fails for a temporarily misnamed file, and passes once the file is restored.
- [x] 3.8 Integration test, in each deployable: the shared Kafka container reports `auto.create.topics.enable=false` (read with `execInContainer` and `kafka-configs.sh`; D13). Verify the test fails when the setting is removed from `TestContainerSupport.kafka()`, and passes once it is restored.

## 4. Test utilities

- [x] 4.1 Unit test first, in each deployable's `src/test`: a mock stubbed with `eqIgnoringTimestamps(expected)` matches an object that differs only in `Instant`, `LocalDate`, `LocalDateTime` and `ZonedDateTime` fields. `eqIgnoring(expected, "eventId")` also ignores `eventId`. Neither matches when another field differs. Then write `TestUtils` in `src/testFixtures` per testing-standards §11. Verify `./gradlew test` passes.

## 5. The rest of the local system

- [x] 5.1 Add the `kafka` service: `apache/kafka:4.4.0` with the full single-node KRaft environment from D1 (node id, process roles, quorum voters, controller listener, an internal and a `127.0.0.1:9094` host listener, replication factor 1 for offsets and transaction state, and `KAFKA_AUTO_CREATE_TOPICS_ENABLE=false`), a named volume, and a health check calling `/opt/kafka/bin/kafka-broker-api-versions.sh` by full path. Verify it reports healthy, and that `/opt/kafka/bin/kafka-configs.sh --describe --all` shows `auto.create.topics.enable=false` and `offsets.topic.replication.factor=1`.
- [x] 5.2 Add the `embedding` service per 1.2, with the model from an environment variable with a default, the model cache in a named volume, a `/health` health check with a cold-download `start_period`, and `127.0.0.1:8090`. Verify that on an empty volume it reports `starting`, not healthy, while the model downloads (`docker compose ps`); that it then becomes healthy; and that it returns a vector for one text.
- [x] 5.3 Write `docker/app.Dockerfile` (multi-stage, module as a build argument, `curl` in the runtime stage, non-root user) and a root `.dockerignore` (D7). Verify `docker build --build-arg …` succeeds for both modules, and that `./gradlew build` still builds no image.
- [x] 5.4 Add the `ingester` and `answering` services: built from the Dockerfile; environment pointing at the Compose addresses, each deployable's own role and `EMBEDDING_BASE_URL`; `depends_on` the three infrastructure services with `condition: service_healthy`; and a `curl` health check against `/actuator/health`. The ingester uses `expose: 8081` and no `ports`; Answering publishes `127.0.0.1:8080`. Verify `docker compose up --wait` on empty volumes brings all five services to healthy.
- [x] 5.5 Unit test, in each deployable: the `postgres` and `kafka` images in the root `compose.yaml` equal `TestContainerSupport`'s constants (D13). Declare `compose.yaml` as an input of each app module's `test` task. Verify with an incremental build: after a green `./gradlew test`, change only one image tag in `compose.yaml`; `./gradlew test` must re-run and fail, naming both images. Restore the tag.

## 6. Compose smoke check in CI

- [x] 6.1 Write `scripts/compose-smoke.sh` (D11). It:
  - runs `down -v`
  - fails on any service with no health check
  - runs `up -d --build --wait` and checks every service is healthy
  - checks role isolation in both directions
  - checks `vector`
  - checks Kafka auto-creation and the internal-topic replication factors
  - checks that the ingester has no host ports (treating the non-zero exit of `docker compose port` as a pass), refuses `localhost:8080` and is reachable inside the network
  - checks each deployable's connections in `pg_stat_activity` (own database, own role) and the `EMBEDDING_BASE_URL` in each deployable's environment
  - restarts without `-v`, then checks health and unchanged `flyway_schema_history` counts
  - prints every service's logs on failure, and always ends with `down -v`

  Verify it passes locally. Then verify it fails, and names the cause, in each of these cases, restoring each afterwards:
  - a service's health check removed
  - the `REVOKE` line removed from the init script
  - a wrong database password for the ingester, which makes the ingester unhealthy; the output must include the ingester's logs
- [ ] 6.2 Add the `compose-smoke` job to `.github/workflows/ci.yml`, on push and pull request, leaving `build` unchanged. Verify with actionlint (`docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:latest -no-color`), and by seeing the job pass on the pushed branch.

## 7. README and docs

- [ ] 7.1 Write `README.md`: what the project is (one line, linking the PRD), prerequisites (Docker with Compose v2, JDK 25 or the auto-provisioned toolchain, and Docker running for `./gradlew build`), `docker compose up` (and `--build` after code changes, `down -v` to reset), the service URLs, `./gradlew build` and `./gradlew evaluationTest`. Verify after committing: clone that commit into the scratchpad, and follow the README word for word with the `*_API_KEY` variables unset (see `learning.md`). All services must be healthy, the build must pass and the evaluation must pass.
- [x] 7.2 Update the docs: the `testing-standards.md` §8 snippets (Testcontainers 2 API, the Kafka factory, `application-test.yml` in testFixtures); `engineering-decisions.md` ADR-016's Flyway and DDL rows (D4); `project-structure.md` (the "no web API" line for the ingester, which now has Spring MVC only for the management port; §1, the Flyway starter and the web and actuator starters; and §2 (the migration example, D5, and `application-test.yml` in `src/testFixtures/resources`); and `tech-stack.md` (the Local runtime row gains Kafka and the embedding server; the Testcontainers rows drop `org.testcontainers:junit-jupiter` and `spring-boot-testcontainers`, use the Testcontainers 2 artifact names, and add the Kafka container). Verify each changed passage against the code it describes.

## 8. Finish

- [x] 8.1 Run `./gradlew spotlessApply`, then `./gradlew build` with no `-q`. Verify `BUILD SUCCESSFUL` and check the test counts: each deployable runs its new unit and integration tests, and the build-logic functional tests ran.
- [ ] 8.2 Run `scripts/compose-smoke.sh` once more from empty volumes after the final build. Verify it passes. Then run `git status` and `git ls-files compose.yaml docker scripts README.md`, and check the root for iCloud `<name> 2` copies.

## Workflow follow-up

- Open the pull request with `/create-pr` (body says `Closes #3`). CI must pass `build`, `compose-smoke` and `evaluationTest`.
- After review, archive with `/openspec-archive-change 3-local-runtime-and-test-infrastructure` as the last commit on the branch.
- Add any lessons to `docs/agents/learning.md`.
