# Proposal

Implements #51 (E1: Cut CI time and skip checks a change can't affect). Parent epic: #1 (E1: Walking skeleton).

## Why

Every pull request that changes code waits about 5 minutes for CI, even one that changes only the web app. Gradle runs every task from scratch, one at a time, with no build cache; the smoke image build runs two Gradle builds one after the other; and the Gradle build, the smoke check and the evaluation suite all run for changes they cannot be affected by. The ticket measured the time and the owner decided which checks a web-only change may skip (#51, "Owner decisions (2026-11-29)").

## What Changes

- **Gradle runs in parallel and uses the build cache.** A root `gradle.properties` turns both on. CI already saves the Gradle home on `main` and restores it read-only on pull requests, so unchanged modules' tasks, tests included, come from the cache. The coverage gates and the empty-tier rules keep firing with the cache on (design D1, D2).
- **The evaluation suite is never restored from the cache**, because it scores with the real model (design D1).
- **The configuration cache stays off**: configuration takes under 2 s, so it would save little and add a new class of build failure (design D3).
- **The change script decides each check separately.** `scripts/ci-changes.sh` keeps its `code` output (false = documentation only) and adds `gradle` (false = documentation and `web/` only) and `smoke` (false = documentation and web source only). Any doubt still sets every output to true (design D4).
- **The `build` check** still always runs the web steps, but skips `./gradlew build` when the change is only documentation and `web/`. It keeps its name and still reports (design D5).
- **`evaluationTest`** is skipped when the change is only documentation and `web/` (owner decision).
- **`compose-smoke`** is skipped when the change is only documentation and the web app's source and lint/type/test config (owner decision). Any web file that changes what the container builds or serves still runs it.
- **The change script diffs without rename detection**, so a moved file counts at its old path too (design D4).
- **The change script has a test** for each path class: documentation only, web source only, web runtime, backend, moved files and unknown base. It runs before each decision and again in the `build` check, so a broken rule can't skip it (design D6).
- **The smoke image build runs Gradle once** for both deployable jars, in one shared builder stage with two final stages (design D7).
- **Docs:** CLAUDE.md, `docs/standards/testing-standards.md`, system design §19, `docs/agents/dev-flow.md`, the README and the workflow comments describe the new skip rules (design D8). The pull request body has a before-and-after table of job times.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `build/ci`: the build check skips the Gradle build, and the evaluation suite is skipped, for changes that are only documentation and the web app; the Compose smoke check is skipped for changes that are only documentation and web source; the change detection is tested per path class; the smoke check builds the deployable jars in one Gradle run. Two wordings are corrected to what the workflow already does: the build runs on pushes to `main` (not every branch), and the smoke check runs on pull requests (not pushes). The web-steps requirement says they run whenever the build check runs.
- `build/quality-gates`: the build uses parallel execution and the build cache, the evaluation suite is never cached, and a cache hit never turns a failing gate green.

## Relies on

- Owner decisions on #51 (2026-11-29): which paths skip `evaluationTest` and `compose-smoke`. They change the CLAUDE.md rule and system design §19's skip rule, both of which this change updates to match.
- The #2 change (`build/ci`, `build/quality-gates`): required check names, the docs-only skip, the JaCoCo gate and its empty-case test.
- The #3 change: `docker/app.Dockerfile`, the locked Gradle cache mount, `scripts/compose-smoke.sh`.
- The #9 change: the web steps inside the `build` check (its design D4), the web image and `.dockerignore`.
- System design §19 (evaluation as a merge gate); PRD §8.1 ("run automatically on every change to the system"), read with the owner's decision that a web-only change cannot change an Answer.
- No ADR is touched: none covers CI.
- PRD §8.1 and row 41 read literally against any skip; they already did for the docs-only skip and are left for the owner (design D8).

## Not in this change

- Changing branch protection or the names of the required checks.
- Splitting the integration tests or reusing Testcontainers between runs.
- Larger CI runners.
- Caching the embedding model in the smoke job (#34): measured to be off the critical path.
- The configuration cache (design D3).
- A BuildKit layer cache for CI (`type=gha`), which the ticket lists as optional (design D7).
- Skipping the web steps when `web/` is unchanged (design D5).
- Widening the ticket-loop merge gate to web-only skips (design D9).
- Rewording the PRD (design D8).

## Impact

- New: `gradle.properties`, `scripts/ci-changes-test.sh`.
- Changed: `scripts/ci-changes.sh`, `.github/workflows/ci.yml`, `.github/workflows/evaluation.yml`, `docker/app.Dockerfile`, `compose.yaml` (build targets), `build-logic/src/main/kotlin/sca.evaluation-test.gradle.kts`, build-logic functional tests for the gates and the evaluation suite under the cache, CLAUDE.md, README, `docs/standards/testing-standards.md`, `docs/design/system-design.md` §19, `docs/agents/dev-flow.md`.
- No change to either deployable's code.
