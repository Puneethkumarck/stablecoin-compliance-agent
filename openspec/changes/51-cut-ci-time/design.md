# Design

## Context

See proposal.md for why. The measurements are in #51.

- There is no `gradle.properties`, so Gradle runs serially with no build cache and no configuration cache.
- `gradle/actions/setup-gradle@v6` saves the Gradle user home on `main` and restores it read-only on pull requests by default. The local build cache lives in that home (`caches/build-cache-1`), so a build cache that is on gets carried from `main` to pull requests with no extra cache step.
- `scripts/ci-changes.sh` prints one output, `code`. Both workflows run it in their own `changes` job, and the three required jobs skip on `code == 'false'`. A failed `changes` job leaves the output empty, and empty means "run".
- The script has no test today.
- `docker/app.Dockerfile` is one parametrised build (`ARG MODULE`). Compose builds the ingester and Answering from it, so BuildKit sees two different `RUN` steps, and the locked Gradle cache mount runs them one after the other, each cold.
- The root `check` depends on `build-logic`'s `check`, so the convention plugins' TestKit tests run in every `./gradlew build`. TestKit fixtures are separate builds in their own folders, so the root `gradle.properties` doesn't reach them.

## Goals / Non-Goals

**Goals:** the payoffs the ticket lists, in its order, each measured on this pull request's own CI runs.

**Non-Goals:** fewer tests, different required checks, a different runner. A change in what any check verifies when it runs.

## Decisions

### D1. `gradle.properties` turns on parallel execution and the build cache

`org.gradle.parallel=true` and `org.gradle.caching=true` at the repository root. No remote cache: the GitHub Actions cache of the Gradle home already moves the local cache from `main` to pull requests, and a remote cache would need a server and a credential (ADR 0011 keeps Stage 1 local). The cache stays read-only on pull requests (setup-gradle's default), so a pull request never writes outputs another branch would read.

Test tasks, integration tests included, are cacheable in Gradle by default, and Testcontainers tests have no undeclared inputs other than the images, which are pinned by tag. That is what lets an unchanged module's tests come from `main`'s cache. **Decided without the owner:** keep them cacheable rather than marking the integration tests `outputs.cacheIf { false }`. Reason: the ticket asks for "tasks, tests included", and an image tag change is a source change that busts the key.

The one exception is `evaluationTest`. It is a `Test` task too, so it would become cacheable, but it scores Answers with the real model, whose behaviour is not a Gradle input, and system design §19 says it scores every change. `sca.evaluation-test` marks it `outputs.cacheIf { false }` and `outputs.upToDateWhen { false }`, so it runs every time it is asked for.

### D2. The gates keep firing with the cache on

A failed task is never stored in the build cache, so a failing gate re-runs and fails again. The risk the cache adds is a *restored* test whose coverage data doesn't come back with it, so the gate sees no `.exec` and either skips or fails wrongly. New TestKit tests cover it:

- a fixture whose tests pass but cover less than the threshold runs `check --build-cache`, deletes its `build/`, and runs again: `test` is `FROM_CACHE` and `jacocoTestCoverageVerification` is still `FAILED`;
- the mirror fixture at the threshold: `test` is `FROM_CACHE` and the gate passes;
- the no-tests fixture (learning.md, "Give every gate a test for the empty case") fails twice with the cache on;
- the empty-tier fixture still passes `build --build-cache`.

The fixtures pass `--build-cache` explicitly, because they don't read the root `gradle.properties`, and each one points the local build cache at its own temporary folder through its `settings.gradle.kts`, because TestKit shares one Gradle home between tests and entries would leak between them.

### D3. No configuration cache

**Decided without the owner**, as the ticket allows ("drop this step if it costs more than it saves"): leave the configuration cache off. Reason: `setup-gradle` saves and restores configuration-cache entries only when the workflow gives it a `cache-encryption-key` secret, which this change can't add (a credential is the owner's), so on CI it would save nothing. Locally it saves only configuration time, and it would add a new class of failure (configuration-cache problems in Spotless, JaCoCo or the module rules) to every build. The `functionalTest` lambda that blocks it stays as it is.

### D4. Three outputs from one change script

`scripts/ci-changes.sh` classifies each changed file and prints three outputs:

| Output | `false` only when every changed file is | Drives |
|---|---|---|
| `code` | documentation | whether `build` runs at all (unchanged) |
| `gradle` | documentation, or anything under `web/` | `./gradlew build` inside `build`, and the `evaluationTest` job |
| `smoke` | documentation, or web app source: `web/src/**`, `web/scripts/**`, `web/eslint.config.js`, `web/tsconfig*.json` | the `compose-smoke` job |

The classes nest (documentation ⊂ web source ⊂ web), so a file that isn't documentation sets `code`, a file outside `web/` sets `gradle`, and a file outside web source sets `smoke`. Any doubt (no base, a failed diff, no changed files) sets all three to `true`. A workflow treats an empty output as `true` too, as it does today, so a failed `changes` job still runs everything. `docker/web.Dockerfile` and `compose.yaml` are outside `web/`, so they set all three, which is stricter than the owner's list asks for and keeps the rule a plain path test.

**Decided without the owner:** `evaluationTest` reads `gradle`, not an output of its own. Reason: the owner's rule for it is exactly "documentation and `web/`", which is the `gradle` class; a fourth output would only repeat it.

### D5. The `build` job keeps its name and always runs the web steps

The job still skips entirely on `code == 'false'`. When it runs, the web steps always run, and `setup-java`, `setup-gradle` and `./gradlew build` run unless `gradle == 'false'`. The job still reports `build`, so the required check is met.

**Decided without the owner:** don't skip the web steps when `web/` is unchanged. Reason: they take about 13 s, the ticket only asks that they run when `web/` changed, and a path rule that skips them would need its own test classes for little gain.

### D6. The change script's test is a plain shell script run by the `build` job

`scripts/ci-changes-test.sh` builds a throwaway git repository in a temporary folder for each case, commits a base and a head, runs `ci-changes.sh` on them, and compares all three outputs with the expected ones. Cases: documentation only, web source only, web runtime (one case per runtime path the owner named, plus `docker/web.Dockerfile` and `compose.yaml`), backend (Java, Gradle, `scripts/`, a workflow, Markdown under `src/`), a mix, and an unknown base (empty, all zeros, unknown commit). It exits non-zero on the first wrong answer and names the case.

It runs as the first step of the `build` job, before the web steps, whatever the change. **Decided without the owner:** a shell test rather than bats or a Gradle task. Reason: bats would be a new tool to install and pin; a Gradle task would not run on web-only pull requests, and the test belongs to the CI rules, not the JVM build. A change to `scripts/` sets every output, so the test always runs with the build that could break it.

### D7. One builder stage for both deployable jars

`docker/app.Dockerfile` gets one `build` stage with no `ARG`, which runs `./gradlew :ingester:ingester-app:bootJar :answering:answering-app:bootJar` once, and two final stages, `ingester` and `answering`, each copying its own jar from it. `compose.yaml` selects them with `build.target`. Both services then ask BuildKit for the same `build` stage, with the same cache key, and BuildKit runs it once. The cache mount keeps `sharing=locked`.

**Decided without the owner:** leave out the optional `type=gha` layer cache. Reason: every pull request changes the build context (`COPY . .`), so the builder stage misses the layer cache whenever Java or Gradle changed, which is the only case where the smoke check now builds those images with real work; the extra moving parts (a buildx container driver, the runtime token action, a CI-only Compose override) cost more than they would save.

### D8. Docs that state the skip rule move together

CLAUDE.md (the model rule), `docs/standards/testing-standards.md` (the evaluation suite paragraph and §15), system design §19, `docs/agents/dev-flow.md` step 6, the README smoke-check line and both workflows' comments. The owner's decision on #51 is the source each one cites.

### D9. The ticket-loop merge gate follows the new skip rule

`.claude/skills/ticket-loop/SKILL.md` lets the loop count a `SKIPPED` check as passed "only when the whole PR diff is documentation". After this change a web-only pull request skips checks too, so the gate would never merge one. **Decided without the owner:** change the gate to "only when `scripts/ci-changes.sh`, run on the pull request's base and head, reports that check as not needed". This edits the loop's own merge authority, which the ticket does not list, so it is named here and in the pull request's "Decided without the owner" rather than filed as a doc update. It widens nothing: the loop may merge exactly what CI's own rule lets through.

### D10. Acceptance criteria without a scenario

Three of the ticket's criteria are not behaviour of the system, so they map to tasks, not spec scenarios: the docs describe the skip rules (task 6.1), the pull request body has a before-and-after table (task 7.2), and `FROM-CACHE` shows on a real CI run (task 7.2). The rest map to scenarios in `build/ci` and `build/quality-gates`.

## Risks / Trade-offs

- [An undeclared test input lets a stale cached test pass] → Tests read only their sources, resources and classpath, which Gradle tracks; images are pinned by tag in code. Every push to `main` re-runs only what changed, and a cache entry is never shared from a pull request.
- [Parallel execution makes two Testcontainers suites compete for the runner] → Each suite starts its own containers; the runner has 4 cores and 16 GB. If either suite turns flaky, record it and serialise the two `integrationTest` tasks with `mustRunAfter`.
- [A path rule skips a check that a file could affect] → The rule lists the only skippable paths; everything else runs. The test covers each class, and the owner chose the lists.
- [This pull request can't show `FROM-CACHE` on its first run, because `main`'s cache has no build-cache entries yet] → One temporary commit sets `cache-read-only: false` on the `build` job's `setup-gradle`, so its run writes a cache scoped to this pull request; the next commit reverts it, and its run restores that cache and must show `FROM-CACHE`. That also proves `setup-gradle` saves `caches/build-cache-1`, which D1 assumes. Both runs are linked in the pull request; the cold-build timing comes from the first one.
- [The web-only skip can only be proven on a pull request that is web-only] → Open two throwaway pull requests into this branch from `probe/51-*` branches (not `feature/51-*`, which the loop would resume), one changing a `web/src/` file and one a `web/nginx/` file, record their check results in this pull request, then close them and delete their branches.

## Migration Plan

Nothing to migrate. Rollback is reverting the commit; the check names don't change.
