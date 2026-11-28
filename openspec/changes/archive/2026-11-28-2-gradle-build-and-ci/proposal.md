# Proposal

Implements #2 (E1: Gradle build and CI). Parent epic: #1 (E1: Walking skeleton).

## Why

The project has a complete plan and no code. Every later ticket in E1, and every feature epic after it, needs the same thing first: a build that compiles the four modules on JDK 25 with pinned versions, enforces the module rules from ADR 0019, gates formatting and coverage, separates the test tiers, and runs in CI. Building this once, before any feature code, means E1's later tickets (#3 to #9) and E2 add behaviour without touching build plumbing. It also lets the PRD §9 "verify before building" checks be done once, with the results recorded in the PRD.

## What Changes

- **One Gradle build** (Kotlin DSL, version catalog, a pinned Gradle wrapper) with one folder per deployable: `ingester/` holding `ingester-app` and `ingester-api`, and `answering/` holding `answering-app` and `answering-api` (layout decided in review, design D1a). The build compiles with a Java 25 toolchain that is provisioned automatically when the local JDK is a different version.
- **Two deployables that start.** `ingester` and `answering` are Spring Boot applications with empty application classes in the root packages `dev.stablecoin.agent.ingester` and `dev.stablecoin.agent.answering`. They carry only the dependencies an empty application needs to start (see design D3). `answering` depends on `ingester-api` and `answering-api`. `ingester` depends only on `ingester-api`.
- **Module rules enforced by the build.** The build fails when `ingester` depends on `answering` or `answering-api`, when an `-api` module depends on a Spring Boot module, or when the two `-api` modules depend on each other.
- **Quality gates in `check`.** Spotless with palantir-java-format, and JaCoCo verification at 80% line and 70% branch coverage, both fail `check` when violated.
- **Test tiers.** Each deployable gets the `test`, `integration-test`, `business-test` and `testFixtures` source sets, and Answering also gets `evaluation-test` (see design D6). Each source set has its own task. `evaluationTest` is never run by `test`, `check` or `build`, passes when it finds no tests, and needs no API key.
- **CI (GitHub Actions).** `./gradlew build` runs on every push and every pull request. `./gradlew evaluationTest` runs on every pull request. Both are required checks on `main`. This needs the repository to be public (decided by the owner on 2026-11-28, because branch protection is unavailable for private repositories on GitHub Free).
- **Version confirmation.** Every dependency used here, and every one the epic lists, is confirmed on Maven Central or npm and pinned in the version catalog. The PRD §9 versions table records the results, including:
  - pgvector 0.8.7 on PostgreSQL 19, with an 18 fallback if needed
  - the Spring AI 2.1 Anthropic and pgvector starters on Spring Boot 4.2, checked in a throwaway project that is not kept
  - any version that differs from the PRD table (for example TypeScript, where npm's latest is now 7.x)
  - Tika, PDFBox and Playwright marked as confirmed by the epic that first uses them (E2 and a later phase), the same way namastack is left to #5

  The placeholder version snippets in `tech-stack.md` and `engineering-decisions.md` are brought in line with the PRD.

## Capabilities

### New Capabilities

- `build/module-structure`: the four modules, which deployables start and from which root packages, and the dependency rules between modules that the build enforces.
- `build/quality-gates`: the Java toolchain, formatting and coverage gates that `check` runs.
- `build/test-tiers`: the test source sets, their tasks, and which tasks `build` includes or leaves out, including the evaluation suite's separation.
- `build/ci`: what CI runs on push and on pull request, and which checks a pull request must pass to merge.
- `build/dependency-versions`: how dependency versions are pinned and where the confirmed versions and the PRD §9 checks are recorded.

### Modified Capabilities

None. There are no living specs yet.

## Not in this change

These belong to other E1 tickets, or would be extra scope:

- Docker Compose, Flyway, databases and roles, the Compose smoke step in CI, the shared Testcontainers setup, `TestUtils` and the README run instructions (#3)
- The `domain`/`application`/`infrastructure` packages, ArchUnit rules, `ErrorCodes`, `GlobalExceptionHandler` and `ApiError` (#4)
- The namastack version and every outbox, Kafka, JPA and Flyway dependency (#5 and later). The epic's per-deployable dependency list arrives with the tickets that use it, because an empty application with JPA and Flyway cannot start without a database, which #3 provides.
- The web app's build and lint, and pinning React and TypeScript in `package.json` (#9). This change only records their confirmed npm versions in PRD §9.
- Spring AI as a kept dependency (E4), and the Bedrock check (Stage 2)
- Any test in `evaluation-test`, and the API-key secret (E6)

## Relies on

- ADR [0019](../../../docs/adr/0019-two-deployables-ingester-and-answering.md): two deployables in one Gradle build with four modules, which never call each other
- ADR [0007](../../../docs/adr/0007-own-orchestration-spring-ai-for-plumbing-only.md): Spring AI for the model connection and vector search only, which is why the starter check is throwaway here
- ADR [0014](../../../docs/adr/0014-java-spring-stack.md): Java and Spring stack
- ADR [0021](../../../docs/adr/0021-self-hosted-embedding-model.md) and [0022](../../../docs/adr/0022-events-over-kafka-with-version-bundles.md): the reasons Kafka and the embedding server come later rather than here
- System design §1 to §5 (deployables, data ownership, module layout) and §19 (`evaluationTest` as a merge gate on every pull request)
- PRD §8.1 (evaluation runs on every change) and §9 (stack and versions table)
- Engineering standards: `tech-stack.md`, `project-structure.md` §1 and §2, `testing-standards.md` §1, §13 and §15, and `engineering-decisions.md` ADR-001

No ADR is contradicted. Three standards texts would disagree with the build, and this change updates them:
- `testing-standards.md` §15 says `evaluationTest` needs a real API key. The ticket and epic say it needs none until E6 adds the first Approved answers, so §15 gains that qualification.
- `project-structure.md` §1 and §2 show a root `subprojects {}` block and hand-wired source sets. They are updated to the convention plugins and test suites in design D1 and D4.
- The ADR-001 snippet in `engineering-decisions.md` declares plugin versions inline. It is updated to use the version catalog.
- `testing-standards.md` §1 names four test source sets. This change adds a fifth kind of test, Gradle TestKit functional tests of the build logic itself (design D8), and §1 is updated to say so.

## Impact

- **New files at the repository root:** the Gradle build files, the version catalog, the wrapper, the build-logic plugins and their tests, and the GitHub Actions workflow.
- **New modules:** `ingester`, `ingester-api`, `answering` and `answering-api`, each with only an application class or no classes yet.
- **Docs updated:** the PRD §9 versions table; `docs/standards/tech-stack.md` (§4 if PostgreSQL falls back, and the §13 catalog snippet); `docs/standards/project-structure.md` §1 and §2; `docs/standards/testing-standards.md` §1 and §15; and the ADR-001 snippet in `docs/standards/engineering-decisions.md`.
- **Repository settings:** the repository becomes public, and `main` gets branch protection that requires the build and `evaluationTest` checks. The owner makes the repository public, after a check that no secrets or private data are committed.
