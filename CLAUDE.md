# CLAUDE.md

Stablecoin Regulation Compliance Agent: answers stablecoin-regulation questions from official legal texts, cites every legal statement to its exact provision, and ties each citation to the version in effect on the as-of date. The product spec is in `docs/PRD.md`.

## Where to look

- **Domain terms** are in `CONTEXT.md`. Name classes, fields, tables and endpoints with its terms (Instrument, Provision, Passage, Citation, Jurisdiction and the rest). Read it before naming anything new.
- **System design** is in `docs/design/system-design.md`: deployables, data ownership, events, pipeline, retrieval, claim checking, records, auth. Follow it when building any of those.
- **Product guide** is "The Illustrated Stablecoin Agent" (https://claude.ai/artifact/Gco5Y2RiY9ADziVPqwLDMe), a Claude artifact with no local copy. It explains the PRD one figure per idea: answer sections, deepest-unit citations, law over time, profiles, the pipeline, the answer record, the quality bar, competitors and rollout. Read it for a quick overview of product behaviour. The PRD wins where they differ; when the PRD changes, read the artifact, edit its HTML and republish to the same link.
- **Architecture diagrams** are two Claude artifacts, with no local copy. Read them with the Artifact tool. `system-design.md` wins where they differ. When the design changes, read the artifact, edit its HTML and republish to the same link.
  - **C4 model** (https://claude.ai/artifact/EWVZRBkTtqdFEqPCcgxmgL): context, containers, and the components inside the ingester and answering. Use it to see which components a piece of work touches and to place new classes.
  - **Scaling design** (https://claude.ai/artifact/LLTTzSTTSebKkLRWyfZBJ6): the model rate limit is the bottleneck, not the database. Covers per-Jurisdiction retrieval fan-out on virtual threads, verdict reuse within a run, the per-role model limiter with admission control, leased Question queue, the citability gate in the record-write transaction, exact vector search until 50 ms per Jurisdiction, and separate embedding pools. It also lists what is deliberately left out (read replicas, Redis, autoscaling, Answer caching, streaming unchecked text) and starting latency targets. Check it before adding concurrency, caching, queues or infrastructure, and mark each item Stage 1 or Stage 2 as the page does.
- **Product decisions** are in `docs/adr/NNNN-*.md`. Check them before changing behaviour around sources, versions, retrieval, tenancy or answer records. They override the engineering standards.
- **Engineering standards** are in `docs/standards/README.md`, which is the index and gives the reading order. Load the Tier 1 docs before writing code. Look up `engineering-decisions.md` and `backend-patterns-template.md` when making a design choice.

## Stack

Java 25 · Spring Boot 4.2 · Gradle Kotlin DSL + version catalog · PostgreSQL with pgvector and full-text · Flyway · Kafka with the namastack transactional outbox · Spring AI · MapStruct · Lombok · React/TypeScript frontend. Versions are in PRD §9 (Kafka client and namastack are not listed there yet); confirm them on Maven Central before pinning.

- **Spring AI** handles only the model connection and vector search ([0007](docs/adr/0007-own-orchestration-spring-ai-for-plumbing-only.md)). We write and test our own code for per-jurisdiction retrieval, as-of-date and authority filtering, claim checking, gap handling and cross-reference following.
- **External calls** go through domain ports, and so do the model, embeddings, storage, auth, archive and event publishing ([0011](docs/adr/0011-staged-hosting-and-data-restriction.md)). Outbound HTTP uses `RestClient` inside a package-private adapter.

## Architecture

The backend is **two deployables** in one Gradle build ([0019](docs/adr/0019-two-deployables-ingester-and-answering.md)), each with its own database. They never call each other.

- `ingester` fetches official texts into the Archive, parses them, and publishes an event for each parsed Version. It serves no API and holds no review or tenant data.
- `answering` consumes those events, holds and serves the Library, owns review state, and is the only service with an API: login, Questions, Answers, Answer records and Profiles.
- Each deployable is a folder with two modules: `ingester/ingester-app` and `ingester/ingester-api`, `answering/answering-app` and `answering/answering-api`. `ingester-api` holds the event records and the Version bundle and manifest formats. `answering-api` holds the public API contract. There is no shared domain module.
- **Events** go through the namastack transactional outbox to Kafka ([0022](docs/adr/0022-events-over-kafka-with-version-bundles.md)). Follow `docs/design/system-design.md` §3 and the pattern in `docs/reference/arcpay-events-outbox-kb.md`. The publisher must run inside the caller's transaction, and consumers skip duplicates by `X-Event-Id`.

Inside each deployable the architecture is hexagonal and dependencies point `application → domain ← infrastructure`. ArchUnit tests enforce this.

- `domain/` holds records, ports, handlers and exceptions. Its only Spring imports are `stereotype`, `transaction` and `data.domain`.
- `application/` holds REST controllers (`@RestController`, never a class-level `@Validated`), security and config.
- `infrastructure/` holds JPA entities, repository adapters, `RestClient` source adapters and the model adapter. Adapters are package-private and reached only through their port.

## House rules

- **Injection:** `@RequiredArgsConstructor` with `private final` fields.
- **Domain models:** records with `@Builder(toBuilder = true)`. A transition returns a new instance. Answer records never change once written ([0009](docs/adr/0009-answer-records-are-immutable.md)).
- **Files:** one public type per file. Enums and records go in `domain/model/`.
- **Transactions:** put `@Transactional` directly on handlers.
- **Exceptions:** domain exceptions are plain `RuntimeException`s with a contextual message and no error code. In Answering, `GlobalExceptionHandler` maps each type to one status and one code in `ApiError(code, status, message, details)`, and anything unmapped is a sanitized 500. The ingester serves no API and has no handler (ADR 0019).
- **Validation:** Spring MVC's built-in validation. Put `@Valid` on request bodies, with the constraints on the request type in the `-api` module, and constraint annotations directly on path, query and header parameters. Never put `@Validated` on a controller class: it moves validation into an AOP proxy whose `ConstraintViolationException` bypasses the error format. `MethodArgumentNotValidException` and `HandlerMethodValidationException` both map to 400 `SCA-ANS-0001` with field details. Business rules are checked in the domain, not with Bean Validation (coding-standards §3.1).
- **Tenancy:** the regulation Library is shared and carries no tenant column. Questions, Answer records and Profiles carry `tenant_id` ([0010](docs/adr/0010-shared-library-tenant-scoped-user-data.md)).
- **JPA:** `@Enumerated(EnumType.STRING)`, native Postgres `uuid` columns with Hibernate's default mapping (no `@JdbcTypeCode(VARCHAR)`), and `@ToString(onlyExplicitlyIncluded = true)` listing only the primary key.
- **MapStruct method names:** `mapToEntity`/`mapToDomain` for entities and `toApi`/`toDomain` for API models.
- **Migrations:** `V{N}__{TICKET}_{description}.sql`.
- **Formatting:** Spotless with palantir-java-format. Run `spotlessApply` before committing.

## Testing

`docs/standards/testing-standards.md` has the full rules.

- **Assertions:** build one expected object and assert it with a single `usingRecursiveComparison()` (AssertJ).
- **Mocks:** BDD Mockito (`given(...).willReturn(...)`). Match arguments with `eqIgnoringTimestamps()` and `eqIgnoring()` from TestUtils.
- **Names:** test methods are `should*` in camelCase; fixtures are `SOME_*` constants in `src/testFixtures/`.
- **Where tests go:** unit tests and ArchUnit in `src/test`, integration tests in `src/integration-test` (Testcontainers pgvector), business/E2E tests in `src/business-test` and the evaluation suite in `src/evaluation-test`.
- **The model:** stub it behind its port in every test layer. Only the separate `evaluationTest` task uses the real model. It scores the approved test set, and CI runs it as a merge gate on every pull request that changes more than documentation.

## Naming decisions

- **Root package:** `dev.stablecoin.agent`. Each deployable has its own: `dev.stablecoin.agent.ingester` and `dev.stablecoin.agent.answering`.
- **Error codes:** `SCA-{AREA}-{NNNN}`, where the area is the deployable that raises the error: `ING` or `ANS` (for example `SCA-ANS-0002`). Numbers run from 1 to 9999. Each deployable has its own `ErrorCodes` class: Answering's in `application/controller/`, the ingester's in `domain/exceptions/`.

## Git

- Branch names: `feature/{issue-number}-{short-description}`.
- Commit messages are concise and explain the why.
- Commit trailers name human co-authors only, never Claude.

## Working principles

Fix build failures you come across, including ones your change didn't cause.

**Learnings** from past sessions are in `docs/agents/learning.md`. Read it before starting work. At the end of a session, add a lesson for each mistake or surprise that cost time and could recur, following the rules at the top of that file.

## Agent skills

### Issue tracker

Issues live in GitHub Issues for this repo, managed with the `gh` CLI. Tickets are grouped under `epic`-labelled issues as sub-issues. See `docs/agents/issue-tracker.md`.

### Triage labels

Uses the five default labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human` and `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one root `CONTEXT.md` plus `docs/adr/`. See `docs/agents/domain.md`.

### Development flow

Each ticket is built as one OpenSpec change named `<issue>-<slug>`: propose, review, apply, PR, archive. This replaces `/implement`, and the living specs go in `openspec/specs/`. See `docs/agents/dev-flow.md` and `openspec/config.yaml`.
