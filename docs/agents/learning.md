# Learnings

Lessons from past sessions: gotchas that cost time once, so the next session avoids them. Each one is a fact the code, config and docs don't already tell you.

## How to add a lesson

At the end of a session, add a lesson for each mistake, dead end or surprise that cost real time and could happen again.
- Put it under the matching area heading, and add a heading if none fits.
- State the rule first, then the evidence in a few words, then the date and ticket.
- Phrase the rule as what to do.
- Before adding, check whether an existing lesson already covers it; if so, sharpen that one instead.
- Delete a lesson once the code or docs make it impossible to repeat, or once it goes stale.

## Gradle and the build

- **A test task with sources but no discovered tests fails in Gradle 9.** For a TestKit fixture that targets some other task, pass `--continue` or give the tier a real test. Seen when `check` failed on `test` before reaching `spotlessJavaCheck`. (2026-11-28, #2)
- **Pass providers or file trees inside lazy task configuration, never a `TaskCollection`.** `executionData(tasks.withType<Test>())` inside `tasks.jacocoTestReport { }` throws `IllegalMutationException`. Read `build/jacoco/*.exec` as a file tree instead. (2026-11-28, #2)
- **Settings plugins cannot read the version catalog.** Pin them inline in `settings.gradle.kts` and record them in PRD §9. That is the one allowed inline version. (2026-11-28, #2)
- **Configure the foojay resolver before running `updateDaemonJvm`.** Without it, Gradle has no download URLs to write. (2026-11-28, #2)
- **With `java-test-fixtures`, a module's main classes reach its test classpath as `<module>-plain.jar`.** Use ArchUnit's `ClassFileImporter.importJar` for a jar. `importPath` and `Location.of(Path)` treat the jar as a directory and import nothing. (2026-11-28, #2)
- **Pass `SKIP_FORMATTING` when a TestKit fixture build runs `check`.** Hand-written fixture Java is not palantir-formatted. Formatting has its own tests in `JavaConventionsTest`. (2026-11-28, #2)
- **Run the build-logic tests without `-q`, or check that `compileKotlin` succeeded, before reading the test-result XML.** When the plugin fails to compile, the old XML stays on disk and looks like a fresh run. (2026-11-28, #26)
- **Give every gate a test for the empty case.** The JaCoCo gate passed a module with code and no tests, because JaCoCo skips verification without execution data. Only `shouldFailCheckWhenCodeHasNoTests` caught it. (2026-11-28, #2)

- **Check the test counts, not just `BUILD SUCCESSFUL`, after moving modules.** Gradle configures a missing module folder as an empty project, so a build with the app modules gone still passed. `settings.gradle.kts` now fails on a missing folder. (2026-11-28, #26)
- **A test suite sees the module's `implementation` dependencies only at runtime.** To use one in test code (for example `JdbcTemplate` or `RestClient` in an integration test), add it to that suite's `...Implementation` configuration. Seen as `package org.springframework.jdbc.core does not exist` in `compileIntegrationTestJava`. (2026-11-28, #3)

## Tests

- **To override a setting when starting the app from a test with `SpringApplicationBuilder`, pass it as a `--name=value` argument to `run(...)`, not through `.properties(...)`.** Builder properties are defaults, so `application.yml` wins over them. `FreshDatabaseContext` connected to `localhost:5432` instead of the container until the datasource URL became an argument. (2026-11-29, #5)
- **Seed a wire-format fixture from a live record, not by hand.** Boot's Jackson 3 `JsonMapper` writes a record's components in declaration order, not alphabetically, so a hand-written `value.json` was wrong. The wire-format IT writes the live record to `build/wire-format/` on a mismatch; copy it from there. (2026-11-29, #5)
- **Assert on log output captured while the context is open, and treat an `ERROR` from `OutboxInstanceRegistry` at the end of an integration run as shutdown noise.** The Testcontainers shutdown hook stops PostgreSQL while Spring's hook is still closing the cached contexts, so the registry logs "terminating connection due to unexpected postmaster exit". `IngesterEmptyDatabaseStartupIT` checks its output before closing. (2026-11-29, #5)
- **A test context started with `SpringApplicationBuilder` gets no random port, so pass `--server.port=0`.** Answering's `application.yml` serves on 8080, so its `FreshDatabaseContext` would clash with a local Compose Answering. The ingester's copy needed nothing, because its server port is `-1`. (2026-11-29, #7)
- **A Kafka test that asserts "nothing was recorded" must first wait for a later record with the same key.** Same-key records stay in order on one partition, so the sentinel's row proves the earlier records were handled. Without it, the duplicate and wrong-type tests pass before the consumer has even read the record. (2026-11-29, #7)
- **To point a Spring app started in a test at a different value, don't repeat its command-line option: a repeated `--name=value` is joined with the first by a comma, not put in its place.** A second `--spring.kafka.bootstrap-servers` gave the client both brokers. `FreshDatabaseContext.startWithKafka` takes the address instead. (2026-11-29, #6)
- **To make Kafka unreachable in a test, cut a Toxiproxy in front of it; don't `docker pause` the broker.** A paused broker's kernel still accepts and buffers produce requests, then applies every buffered attempt on resume, which creates duplicates. The broker must advertise the proxy's address (`withListener(..., supplier)`), and Toxiproxy must be started first, because the supplier is read while Kafka starts. See `OutageKafka`. (2026-11-29, #6)
- **Before reading a counter in a context with a fresh consumer group, wait until the group's committed offsets equal the end offsets on every partition.** A same-key sentinel drains only its own partition, and a fresh group starts from the earliest offset on all of them, so old poison records kept moving the counter. A partition the group never committed on is drained only when it is empty. See `ConsumerGroupDrain`. (2026-11-29, #8)
- **Test a missing retry limit in a unit test, not through the dead-letter IT.** With an attempt limit the error handler does try to recover a good record, but the dead-letter send fails, because its value is an event and the producer takes `byte[]`. The record is sought back and retried, so `DatabaseOutageIT` still passed. `ConsumerErrorHandlingTest` uses a null value, where a recovery succeeds and shows. (2026-11-29, #8)
- **Build a poison record for an error-handler unit test by running the real `ErrorHandlingDeserializer`.** `DeadLetterPublishingRecoverer` takes the original value bytes from the deserializer's exception header, not from the exception it is handed. Without the header, the copy had a null value. (2026-11-29, #8)
- **To test that a setting is written in a config file, read the key as a raw string, not by binding its settings class.** namastack's defaults equal several of our production values (exponential, ×2, 60 s cap, stop-on-first-failure), so a bound `OutboxProperties` passed with those keys deleted. (2026-11-29, #6)

## Versions and dependencies

- **Spring Boot 4.2 manages JUnit 6, so pick the JUnit 6 variant of test libraries,** for example `archunit-junit6`. Check `spring-boot-dependencies-<version>.pom` before choosing a JUnit 5 artifact. (2026-11-28, #2)
- **Filter preview versions out of Maven Central's `<release>` tag.** It is sometimes a beta: MapStruct 1.7.0.Beta2 and WireMock 4.0.0-beta were listed while 1.6.3 and 3.13.2 were the stable releases. (2026-11-28, #2)
- **Spring AI 2.1.0 manages Anthropic Java SDK 3.8.0, not the latest 3.14.0.** Read the resolved version from the dependency tree. (2026-11-28, #2)
- **Spring AI's pgvector store needs an `EmbeddingModel` bean, and the Anthropic starter provides none.** Stub one in any check that starts both starters. (2026-11-28, #2)
- **Spring Kafka 4.2's JSON type mapper always trusts `java.lang` and `java.util`, and `addTrustedPackages` only adds to that list.** To accept only contract types, set a `JacksonJsonTypeResolver` on the deserializer, as `KafkaConsumerConfiguration` does. A `java.util.HashMap` type header otherwise deserializes and only fails later, as a `ClassCastException` in the listener. (2026-11-29, #7)
- **In Spring Kafka 4.2, a failed recovery of a non-retryable record is redelivered on the next poll with no backoff, and `DefaultBackOffHandler` sleeps on the consumer thread, so every partition that consumer owns waits.** A dead-letter send that fails at once (an ACL, a record too large) spins the thread unless the recoverer pauses itself. Review found it after the design assumed producer timeouts set the pace. (2026-11-29, #8)
- **Boot 4.2's listener container factory ignores a `ConsumerFactory<String, X>` bean, yet that bean still makes Boot's own factory back off.** Boot injects `ConsumerFactory<Object, Object>`. Set deserializers on Boot's factory through a `DefaultKafkaConsumerFactoryCustomizer` instead. (2026-11-29, #7)

## Git and GitHub

- **After committing a new folder, confirm it is tracked with `git ls-files <dir>`.** The `build/` ignore rule silently matched `openspec/**/specs/build/`, and the spec deltas were missing from a commit. (2026-11-28, #2)
- **Read review comments from each review's own endpoint as well:** `gh api repos/{owner}/{repo}/pulls/<n>/reviews/<id>/comments`. Comments in a pending review don't appear in `pulls/<n>/comments`. (2026-11-28, #26)
- **Put pull-request-only checks in their own workflow.** A job skipped by `if:` still reports a check, and a skipped check satisfies a required check. (2026-11-28, #2)
- **When `compose-smoke` fails at `apt-get update` with "Unable to connect to archive.ubuntu.com", check whether the archive is reachable from your machine (`curl -m 10 http://archive.ubuntu.com/ubuntu/`) before debugging.** It was a Canonical outage, and re-running the job couldn't fix it until the archive came back. (2026-11-29, #6)
- **Before designing around a ticket's timing premise, read the baseline run's own log for the step it names.** #51 assumed the smoke image build ran two cold Gradle builds. PR #50's log showed 76 s and then 27 s, because the second reused the dependencies in the shared cache mount, so merging them saved nothing. (2026-11-29, #51)
- **Change one variable per CI timing sample, and take more than one sample before judging a percentage.** Two cold `./gradlew build` runs of nearly the same code took 199 s and 253 s on `ubuntu-latest`, and the slower run also had two settings changed. (2026-11-29, #51)
- **To show `FROM-CACHE` on a pull request before `main` has written the cache, set `cache-read-only: false` on `setup-gradle` in a temporary commit, wait for its run to finish, then re-run the `build` job.** The re-run restores what the first attempt saved. Pushing again before the run finishes cancels it, because the workflow cancels in-progress runs. (2026-11-29, #51)
- **Don't trust the exit code of `gh pr checks --watch`; read its last lines, or run `gh pr checks <pr> --required` after it.** It printed `HTTP 504: Gateway Timeout` and exited 0 while `build` and `compose-smoke` were still pending. (2026-11-29, #9)

## OpenSpec

- **Before proposing a ticket, look for its branch with `git branch -a --list '*feature/<n>-*'`.** The proposal may already be committed there while `main` shows no change folder. #4's reviewed proposal sat on its feature branch, and checking `openspec/changes/` on `main` reported nothing in progress. (2026-11-29, #4)
- **Quote any `openspec/config.yaml` rule that contains `#`.** Unquoted, the `#` starts a YAML comment, so the rule reaches agents cut short: the proposal rule read only ``Start with a link to the ticket (`Implements``, and the archive guidance only ``The pull request body says `Closes``. Both are quoted now; check a new rule with `ruby -ryaml -e 'p YAML.load_file("openspec/config.yaml")'`. (2026-11-28, #2; fixed 2026-11-29, #37)
- **When the owner decides something in the session, comment the decision on the ticket before a doc cites it as "decided by the owner".** #9's system design line cited the owner, but #9's only comment still asked the owner to choose, and the round 2 review flagged it. (2026-11-29, #9)
- **When briefing the proposal reviewer, also ask it which design decisions set a rule that the system design or an ADR doesn't state yet. Each one is owner-level, even when it contradicts nothing.** #9's same-origin forwarding (the browser reaches Answering only through `/answering/`) passed the proposal review as "fits §18". The code reviewer then flagged it as a missing system-design rule, and the ticket parked after it was built. (2026-11-29, #9)

## Web app

- **Run npm under the pinned Node in a container (`docker run --rm -v "$PWD:/repo" -w /repo/web node:26.13.1-alpine ...`), never the host's Node 23.** `eslint` 10 and `vitest` 5 don't support Node 23, and `engine-strict` refuses it. The `node_modules` the container installs holds musl binaries (rolldown), so the host can't run it either. (2026-11-29, #9)
- **To find an address baked into the web build, grep for `answering:`, `localhost` or the port, not `http://`.** React's bundle contains the W3C namespace URLs (`http://www.w3.org/...`). (2026-11-29, #9)
- **Keep nginx's SPA fallback away from `/assets/`, and give the smoke check a missing-asset request that expects a 404.** `try_files $uri /index.html` served the page with 200 `text/html` for a missing script, so a check on the page alone passed with a broken bundle. (2026-11-29, #9)
- **nginx exits at start when a `proxy_pass` host doesn't resolve.** The web container needs Answering up and resolvable first, so Compose starts it only after Answering is healthy. (2026-11-29, #9)

## Local environment

- **The repository lives under `~/Documents`, which iCloud Drive syncs, with "optimize storage" on.** During a `git mv` restructure, it renamed the moved folders to `ingester 2/` and `answering 2/` at the repo root. After moving folders, run `ls` and look for `<name> 2` copies, and compare their contents with `git show HEAD:<path>` before moving them back. Better still, keep the clone outside iCloud-synced folders. (2026-11-28, #26)

- **Docker runs on OrbStack, which may be stopped.** Check `docker info`. Start it with `orb start`, which can report a timeout while the daemon still comes up. (2026-11-28, #2)
- **The shell exports `*_API_KEY` variables.** For a "needs no API key" check, unset them first: `env $(env | grep _API_KEY | cut -d= -f1 | sed 's/^/-u /') ./gradlew evaluationTest`. (2026-11-28, #2)
- **The default JDK is 23, and JDK 25 is installed through SDKMAN,** which Gradle's toolchain detection finds without a download. (2026-11-28, #2)
- **Testcontainers here reads `~/.testcontainers.properties`, whose `docker.host` is `/var/run/docker.sock`, a link to Docker Desktop's socket, not OrbStack's.** Testcontainers then reports "Could not find a valid Docker environment" while the `docker` CLI works. Run Gradle with `DOCKER_HOST=unix://$HOME/.orbstack/run/docker.sock`, or point that file at the OrbStack socket. (2026-11-28, #3)
- **Run actionlint through Docker as `docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:latest -no-color`.** It takes `-no-color`, not `-color=never`. (2026-11-28, #2)

## Docker and Compose

- **For an exposed but unpublished port, `docker compose port` (Compose v5) prints `invalid IP:0` and exits 0.** Don't read its exit code as "not published"; check for a `:0` mapping, or read `NetworkSettings.Ports` with `docker inspect`. (2026-11-28, #3)
- **`pg_isready` doesn't authenticate, so its user and database flags prove nothing.** During first-start init the server listens only on the Unix socket, so `pg_isready -h 127.0.0.1` (TCP) is what gates on init having finished. (2026-11-28, #3)
- **PostgreSQL 18+ images mount their volume at `/var/lib/postgresql`, not `/var/lib/postgresql/data`.** Check `Config.Volumes` with `docker inspect` before writing a volume. (2026-11-28, #3)
- **Once any `KAFKA_*` variable is set, `apache/kafka` uses `/etc/kafka/docker/server.properties`, whose `log.dirs` is under `/tmp`.** Set `KAFKA_LOG_DIRS` to the volume's path, or a restart loses the data. (2026-11-28, #3)
- **Give a Gradle BuildKit cache mount `sharing=locked` when Compose builds several images from it.** The parallel builds failed on CI with "Timeout waiting to lock journal cache". A warm local cache hid it, so clear the build cache (`docker builder prune -af`) before trusting a local image build. (2026-11-28, #3)
- **Under `set -o pipefail`, don't end a pipe with `grep -q` on a long input.** `grep -q` exits at its first match, the writer gets SIGPIPE, and the pipe reports failure. The smoke check failed on CI with "kafka does not have X: X". Capture the output first and match it with `grep -q pattern <<<"$output"`. (2026-11-28, #3)
- **The TEI embedding image is amd64 only.** Give its Compose service `platform: linux/amd64`, so OrbStack runs it under Rosetta. (2026-11-28, #3)
- **A Compose smoke run with no unknown-topic warning doesn't test start order.** It means the ingester created the topic before Answering subscribed. To check that Answering recovers, start it without the ingester, then start the ingester and time the partition assignment. (2026-11-29, #7)

## Kafka

- **A timed-out `send(...).get(timeout)` does not cancel the Kafka send.** The producer keeps the batch until `delivery.timeout.ms` (default 120 s) and may deliver it after the outbox has already retried. Keep `delivery.timeout.ms` below the handler's wait; `ProducerTimeoutCheck` enforces it at startup. (2026-11-29, #6)
- **kafka-clients never calls the value deserializer for a null value, so `ErrorHandlingDeserializer` can't catch it.** The record reaches the listener with a null value and no failure header. `SourceFetchFailedListener` turns it into a `DeserializationException`; without that, a tombstone would be retried forever. (2026-11-29, #8)
- **Turn off `DefaultErrorHandler.setResetStateOnExceptionChange` when retrying without limit.** During a database outage the root cause flips between a failed rollback and a failed connection, and the default restarts the backoff at its first interval on every change, so it never grows. (2026-11-29, #8)
- **`RetryListener.failedDelivery` also fires once for a record classified non-retryable, just before it is recovered.** Filter poison out before counting retries. (2026-11-29, #8)
- **To read producer settings with their defaults, use `ProducerConfig.configDef().parse(map)`, not `new ProducerConfig(map)`.** Both require `bootstrap.servers` and both serializers, but the constructor also logs the whole config at INFO. (2026-11-29, #6)
