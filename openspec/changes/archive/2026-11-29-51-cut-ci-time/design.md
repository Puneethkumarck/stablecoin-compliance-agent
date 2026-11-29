# Design

## Context

See proposal.md for why. The measurements are in #51.

- There is no `gradle.properties`, so Gradle runs serially with no build cache and no configuration cache.
- `gradle/actions/setup-gradle@v6` saves a subset of the Gradle user home, which its docs say includes `caches/build-cache-1`, the local build cache. By default it writes only from the default branch; other branches read. A pull request run can restore entries written on `main`, and falls back from its own job's entry to other jobs' entries on the same OS. So a build cache that is on gets carried from `main` to pull requests with no extra cache step. `evaluationTest` never runs on `main`, so its job restores another job's entry, which is enough for dependencies and is never used for its own outputs (D1).
- `scripts/ci-changes.sh` prints one output, `code`. Both workflows run it in their own `changes` job, and the three required jobs skip on `code == 'false'`. A failed `changes` job leaves the output empty, and empty means "run".
- The script has no test today.
- `docker/app.Dockerfile` is one parametrised build (`ARG MODULE`). Compose builds the ingester and Answering from it, so BuildKit sees two different `RUN` steps, and the locked Gradle cache mount runs them one after the other. The ticket read both as cold; PR #50's smoke log shows the first took 76 s and the second only 27 s, because it reused the dependencies the first had downloaded into the mount (see the D7 outcome).
- The root `check` depends on `build-logic`'s `check`, so the convention plugins' TestKit tests run in every `./gradlew build`. TestKit fixtures are separate builds in their own folders, so the root `gradle.properties` doesn't reach them.

## Goals / Non-Goals

**Goals:** the payoffs the ticket lists, in its order, each measured on this pull request's own CI runs.

**Non-Goals:** fewer tests, different required checks, a different runner. A change in what any check verifies when it runs.

## Decisions

### D1. `gradle.properties` turns on parallel execution and the build cache

`org.gradle.parallel=true` and `org.gradle.caching=true` at the repository root. No remote cache: the GitHub Actions cache of the Gradle home already moves the local cache from `main` to pull requests, and a remote cache would need a server and a credential . The cache stays read-only on pull requests (setup-gradle's default), so a pull request never writes outputs another branch would read.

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

**Decided without the owner**, as the ticket allows ("drop this step if it costs more than it saves"): leave the configuration cache off. Reason: configuration takes about 0.7 s for `./gradlew help` and 1.6 s for `./gradlew build --dry-run` on a warm daemon (measured 2026-11-29), so the most it could save is about 1–2 s per build. Turning it on adds a new class of failure (configuration-cache problems in Spotless, JaCoCo, the module rules or later plugins) to every build. The `functionalTest` lambda that blocks it stays as it is.

### D4. Three outputs from one change script

`scripts/ci-changes.sh` classifies each changed file and prints three outputs:

| Output | `false` only when every changed file is | Drives |
|---|---|---|
| `code` | documentation | whether `build` runs at all (unchanged) |
| `gradle` | documentation, or anything under `web/` | `./gradlew build` inside `build`, and the `evaluationTest` job |
| `smoke` | documentation, or web app source: `web/src/**`, `web/scripts/**`, `web/eslint.config.js`, `web/tsconfig*.json` | the `compose-smoke` job |

The classes nest (documentation ⊂ documentation or web source ⊂ documentation or `web/`), so a file that isn't documentation sets `code`, a file outside `web/` sets `gradle`, and a file outside web source sets `smoke`. Any doubt (no base, a failed diff, no changed files) sets all three to `true`. The diff runs with `--no-renames`, so a moved file is listed at its old path as a deletion and at its new one as an addition; without it, `git mv ingester/src/A.java docs/A.java` would list only `docs/A.java` and skip every check. A workflow treats an empty output as `true` too, as it does today, so a failed `changes` job still runs everything. `docker/web.Dockerfile` and `compose.yaml` are outside `web/`, so they set all three, which is stricter than the owner's list asks for and keeps the rule a plain path test.

**Decided without the owner:** `evaluationTest` reads `gradle`, not an output of its own. Reason: the owner's rule for it is exactly "documentation and `web/`", which is the `gradle` class; a fourth output would only repeat it.

### D5. The `build` job keeps its name and always runs the web steps

The job still skips entirely on `code == 'false'`. When it runs, the web steps always run, and `setup-java`, `setup-gradle` and `./gradlew build` run unless `gradle == 'false'`. The job still reports `build`, so the required check is met.

**Decided without the owner:** don't skip the web steps when `web/` is unchanged. Reason: they take about 13 s, the ticket only asks that they run when `web/` changed, and a path rule that skips them would need its own test classes for little gain.

### D6. The change script's test is a plain shell script, run before the decision and again in `build`

`scripts/ci-changes-test.sh` builds a throwaway git repository in a temporary folder for each case, sets a local `user.name` and `user.email` (CI runners have none), commits a base and a head, runs `ci-changes.sh` on them, and compares all three outputs with the expected ones. Cases: documentation only, web source only, web runtime (one case per runtime path the owner named, plus `docker/web.Dockerfile` and `compose.yaml`), backend (Java, Gradle, `scripts/`, a workflow, Markdown under `src/`), a mix, a moved file (source into `docs/`, and into `web/src/`), a base branch that moved on past the merge base (only the head side's files count), and an unknown base (empty, all zeros, unknown commit). It exits non-zero on the first wrong answer and names the case. It is bash 3.2-safe, so it also runs on macOS.

It runs in two places:
- **In each `changes` job, before the decision step.** If it fails, the job fails before it writes any output, every output is empty, and every job runs. This is what stops a broken rule from skipping its own test: the rule under test can't decide whether its test runs.
- **As the first step of the `build` job.** The `changes` job is not a required check, so a failure there would otherwise not block the merge. With every output empty, `build` runs, re-runs the test, and fails the required check.

**Decided without the owner:** a shell test rather than bats or a Gradle task. Reason: bats would be a new tool to install and pin; a Gradle task would not run on web-only pull requests, and the test belongs to the CI rules, not the JVM build.

### D7. One builder stage for both deployable jars

`docker/app.Dockerfile` gets one `build` stage with no `ARG`, which runs `./gradlew :ingester:ingester-app:bootJar :answering:answering-app:bootJar` once, and two final stages, `ingester` and `answering`, each copying its own jar from it. `compose.yaml` selects them with `build.target`. Both services then ask BuildKit for the same `build` stage, with the same cache key, and BuildKit runs it once. The cache mount keeps `sharing=locked`.

**Decided without the owner:** leave out the optional `type=gha` layer cache. Reason: every pull request changes the build context (`COPY . .`), so the builder stage misses the layer cache whenever Java or Gradle changed, which is the only case where the smoke check now builds those images with real work; the extra moving parts (a buildx container driver, the runtime token action, a CI-only Compose override) cost more than they would save.

**Outcome, measured on CI (2026-11-29):** the shared stage works (one BuildKit vertex, one Gradle run), but it doesn't shorten the image-build phase: 135 s on PR #50 (76 s + 27 s of Gradle) against 132 s here (105 s of Gradle). The cost is the cold Gradle home in Docker (dependency download and the `build-logic` compile), not a duplicated build. The owner then decided (comment on #51, 2026-11-29) that in CI the jars are built on the runner instead: D11.

### D11. In CI, the smoke check builds the jars on the runner (owner decision)

The `compose-smoke` job sets up Java and `setup-gradle` like `build` does. It runs `./gradlew :ingester:ingester-app:bootJar :answering:answering-app:bootJar` on the runner, restoring `main`'s Gradle home and build cache, so unchanged modules compile `FROM-CACHE`. It then runs `scripts/compose-smoke.sh` with `DEPLOYABLE_JARS=prebuilt`.

`docker/app.Dockerfile` chooses where the jars come from with a global build argument, `JARS` (default `build`):
- `build`: the D7 builder stage compiles both jars in Docker. Local `docker compose up --build` stays one command with no host JDK.
- `prebuilt`: a `scratch` stage copies the two jars from `ingester/ingester-app/build/libs/` and `answering/answering-app/build/libs/`.

`FROM ${JARS} AS jars` selects one of them, and BuildKit never builds the stage it doesn't use. Both final stages copy from `jars`. `compose.yaml` passes `JARS: ${DEPLOYABLE_JARS:-build}`.

`.dockerignore` keeps excluding `**/build` but lets those two jar files through. Before building the images, `compose-smoke.sh` fails with a clear message when `DEPLOYABLE_JARS=prebuilt` and either jar is missing. Without that check, a stale or absent jar would surface only as an unclear `COPY` error.

**Trade-off:** CI no longer exercises the in-Docker build path that local runs use. That path is the D7 stage, which builds the same two Gradle tasks, and the rest of the Dockerfile (the runtime stage and both final stages) is shared, so the only difference is where Gradle runs. A local `docker compose up --build` still uses it, and the README keeps documenting it.

### D8. Docs that state the skip rule move together

Each site and its new rule:

| Site | Today | After |
|---|---|---|
| CLAUDE.md, Testing, "The model" | evaluation runs "on every pull request that changes more than documentation" | "…that changes more than documentation and the web app (`web/`)" |
| `testing-standards.md` line 144 (fifth suite) | "every pull request that changes more than documentation" | same wording as CLAUDE.md |
| `testing-standards.md` §15, line 1019 | "a documentation-only pull request skips it" | "a pull request that changes only documentation and `web/` skips it … (decided by the owner, 2026-11-29, #51)" |
| system design §19, line 278 | docs-only skip | docs-and-`web/` skip, citing #51 |
| `dev-flow.md` step 6 | "A documentation-only pull request reports all three as skipped" | adds that a web-only pull request skips `./gradlew build` and the evaluation suite, and web source alone also skips smoke |
| README smoke line 80 | "every push and pull request that changes more than documentation" | "every pull request, except one that changes only documentation and web app source" |
| `ci-changes.sh` header, both workflows' `changes` comments, `ci.yml` job comments | "only documentation changed" | the three outputs and what each skips |

PRD §8.1 ("run automatically on every change to the system") and PRD row 41 ("merge gate on every pull request") already read literally against the docs-only skip and are left as they are: the PRD is the owner's to reword, and the pull request raises it.

### D9. The ticket-loop merge gate stays as it is

`.claude/skills/ticket-loop/SKILL.md` lets the loop count a `SKIPPED` check as passed only when the whole pull request diff is documentation. After this change, a web-only pull request also reports skipped checks, so the loop will not merge one and will park it instead. Widening the gate would change the loop's unattended merge authority, which the ticket doesn't ask for, so this change leaves it alone and the pull request raises it for the owner.

### D10. Acceptance criteria without a scenario

Some of the ticket's criteria are measurements or deliverables rather than behaviour that stays true, so they map to tasks, not spec scenarios: the cold build faster than 270 s, 199 s measured and accepted by the owner in place of the 30% target (comment on #51, 2026-11-29), `FROM-CACHE` on a real CI run (task 6.1), the smoke image build measurably shorter than ~2 min (task 6.1, through D11), a real web-only pull request (task 6.2), the docs describing the skip rules (task 5.1) and the before-and-after table in the pull request body (task 6.1). The rest map to scenarios in `build/ci` and `build/quality-gates`.

## Risks / Trade-offs

- [An undeclared test input lets a stale cached test pass] → Tests read only their sources, resources and classpath, which Gradle tracks; images are pinned by tag in code. Every push to `main` re-runs only what changed, and a cache entry is never shared from a pull request.
- [Parallel execution makes two Testcontainers suites compete for the runner] → Each suite starts its own containers; the runner has 4 cores and 16 GB. If either suite turns flaky, record it and serialise the two `integrationTest` tasks with `mustRunAfter`.
- [A path rule skips a check that a file could affect] → The rule lists the only skippable paths; everything else runs. The test covers each class, and the owner chose the lists.
- [This pull request can't show `FROM-CACHE` on its first run, because `main`'s cache has no build-cache entries yet] → One temporary commit sets `cache-read-only: false` on the `build` job's `setup-gradle`, so its run writes a cache scoped to this pull request's merge ref. Once that run has finished (pushing earlier would cancel it, because the workflow cancels in-progress runs), re-run its `build` job, which restores that entry and must show `FROM-CACHE`. That also proves `setup-gradle` saves `caches/build-cache-1`. Then push a commit reverting the temporary one. The runs are linked in the pull request; the cold-build timing comes from the first one.
- [BuildKit on the runner doesn't merge the shared stage across the two Compose services] → The smoke job's log is checked for a single `bootJar` run. If it runs twice, the second run still gets Gradle's build cache from the shared cache mount, and the fallback is to build both services with one `docker compose build` call, which Compose sends as one build.
- [Absolute paths in test task inputs break cache hits] → `sca.compose-file`, `-Dsca.jdk25` and `-Dsca.catalog` pass absolute paths. GitHub runners always check out to the same path, so CI hits; a developer's clone at another path simply misses.
- [The web-only skip can only be proven on a pull request that is web-only] → Open two throwaway pull requests into this branch from `probe/51-*` branches (not `feature/51-*`, which the loop would resume), each waiting for its runs to finish, one changing a `web/src/` file and one a `web/nginx/` file, record their check results in this pull request, then close them and delete their branches.

## Migration Plan

Nothing to migrate. Rollback is reverting the commit; the check names don't change.
