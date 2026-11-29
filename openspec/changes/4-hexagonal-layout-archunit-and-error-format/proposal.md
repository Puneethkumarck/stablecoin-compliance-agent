# Proposal

Implements #4 (E1: Hexagonal layout, ArchUnit and error format). Parent epic: #1 (E1: Walking skeleton).

## Why

After #2 and #3 both deployables build, start, migrate and report health, but nothing stops code from landing in the wrong layer, and Answering has no error format. #5 adds the first domain port and adapter in the ingester, and E2–E4 add Answering's first endpoints. Putting the layout, its ArchUnit rules and the error format in place now means those tickets are checked from their first class, and every endpoint returns the same error shape from the start.

## What Changes

- **Packages:** `domain/`, `application/` and `infrastructure/` under each deployable's root package (`dev.stablecoin.agent.ingester`, `dev.stablecoin.agent.answering`).
- **ArchUnit rules in each deployable's `src/test`** (testing-standards §10), run by `check`:
  - every class sits in one of the three layers, except the deployable's main application class. This rule is not in the ticket. It was added after review to enforce the ticket's packages line (design D3, confirmed by the owner)
  - dependencies point `application → domain ← infrastructure`, and application and infrastructure never depend on each other
  - the domain imports Spring only from `stereotype`, `transaction` and `data.domain`
  - the domain does not use JPA (`jakarta.persistence`). This rule is not in the ticket. The owner added it during proposal, because testing-standards §10 already requires it
  - adapters (infrastructure classes that implement a domain port, directly or through a superclass) are package-private
  - the ingester has no REST controllers, so a `@RestController` in the ingester fails the build
- **Negative tests:** each rule has a committed test that runs it against a test-only class that breaks it and shows the violation is reported. Rules that match no classes yet are explicitly allowed to be empty, rule by rule.
- **Error codes:** an `ErrorCodes` class in each deployable, giving `SCA-ING-NNNN` and `SCA-ANS-NNNN` for numbers 1–9999. The ingester's sits beside its domain exceptions, because it has no controller package.
- **Answering's error format:** `ApiError(code, status, message, details)` in `answering-api`, and a `GlobalExceptionHandler` in Answering that maps every exception raised while Spring MVC handles a request:
  - an invalid request (a body, path variable, query parameter or header that fails validation) → 400 `SCA-ANS-0001`, with each invalid field or parameter and its messages in `details`
  - a return value that breaks its own declared constraint → 500 `SCA-ANS-0050`, because it is a server-side defect (not in the ticket; design D10, confirmed by the owner)
  - other request errors that Spring MVC raises keep their HTTP status, with the reason phrase as the message. 404 → `SCA-ANS-0002` and any other 4xx → `SCA-ANS-0001` (confirmed by the owner). Any 5xx → `SCA-ANS-0050`, logged
  - any unmapped exception, which includes every domain exception until E4 maps its own → 500 `SCA-ANS-0050`, with the generic status phrase as the message. It is logged and never exposes details
- **Only Answering gets a handler,** because the ingester serves no API (ADR 0019). This departs on purpose from the epic's "in each deployable". `docs/plan/epics.md` is corrected to match.
- **Validation is Spring MVC's built-in validation** (owner decision). `@Valid` goes on request bodies, and constraint annotations go directly on path, query and header parameters. Controllers never carry a class-level `@Validated`, because in Spring Framework 7 that moves validation into an AOP proxy whose `ConstraintViolationException` would bypass the error format and surface as a 500. Both validation exceptions (`MethodArgumentNotValidException` and `HandlerMethodValidationException`) map to 400 with details.
- **`RestControllerAbstractTest`** in Answering's `testFixtures` (testing-standards §8), with MockMvc and `assertApiError()`. `withRole()` waits for E5, which brings Spring Security.
- **Bean Validation in Answering** (`spring-boot-starter-validation`), so controllers can validate bodies and parameters and the 400 mapping can be tested with real errors.
- **The standards are updated in this change, so no doc contradicts it** (owner request). See design D13:
  - `CLAUDE.md`
  - coding-standards §2.6, §3.1, §3.2 and §7.1
  - testing-standards §8 (the forbidden-error code) and §10
  - backend-patterns-template §5, §6, §7, §8 and §14.6
  - engineering-decisions ADR-008 and ADR-009
  - project-structure
  - epics.md

## Capabilities

### New Capabilities

- `build/architecture-rules`: the hexagonal layering both deployables must follow and the build enforces: classes in layers, the dependency direction, the domain's allowed Spring and JPA imports, package-private adapters, no REST controllers in the ingester, and the negative tests that prove each rule still fires.
- `answering/api-errors`: the error response Answering's endpoints return: its shape, the `SCA-ANS-` codes, the status for each kind of failure, and what a 5XX response may expose.
- `ingester/error-codes`: the ingester's `SCA-ING-NNNN` code format and where its codes are defined when it has no API.

### Modified Capabilities

None. The root-package rule in `build/module-structure` stays as it is, and the new rules run beside it.

## Not in this change

- Real domain exceptions and their 4xx mappings: each arrives with the epic that raises it, starting with E4 (for example `QuestionNotFoundException`).
- `withRole()` in `RestControllerAbstractTest`, security error mappings (401, 403) and `Roles`: E5. Until E5 maps them, a security exception would reach the catch-all and return 500, so no endpoint may rely on `@RolesAllowed` before then.
- Cross-parameter constraints and their error mapping: with the first endpoint that needs one.
- Errors raised before Spring MVC handles a request, such as in a servlet filter. They still go through Boot's `/error`, which E5 revisits with Spring Security.
- Functional `RouterFunction` endpoints in the ingester. The no-controller rule catches annotated controllers only. Nothing uses functional endpoints, and adding one would be a design change reviewed on its own.
- The `EventPublisher` port, the outbox adapter and `source.fetch-failed`: #5.
- Archiving the #3 change. `openspec/changes/3-local-runtime-and-test-infrastructure/` is still unarchived on `main`, because its archive commit stayed on the #3 branch after the merge. That is fixed separately, not here.

## Relies on

- ADR 0019 (two deployables; only Answering has an API)
- ADR 0011 (external calls through domain ports, so adapters sit behind ports)
- ADR 0014 (Java and Spring stack)
- System design §1 (the ingester serves no API) and §5 (modules)
- CLAUDE.md "Architecture" and "Naming decisions" (root packages, error codes)
- coding-standards §2.6 (domain exceptions, error-code convention), §3.1 (controllers), §3.2 (`GlobalExceptionHandler`), §7.4 (`ApiError`)
- testing-standards §8 (`RestControllerAbstractTest`) and §10 (architecture tests)
- project-structure §3 (package tree)

## Impact

- New production code: three layer packages per deployable (each with a `package-info.java`), the two `ErrorCodes` classes, `GlobalExceptionHandler` in Answering, and `ApiError` in `answering-api`.
- New tests: an ArchUnit rules class and its negative tests per deployable (`src/test`), `ErrorCodes` unit tests, an `ApiError` unit test in `answering-api`, and a `GlobalExceptionHandler` integration test in Answering (`src/integration-test`).
- Dependencies, all managed by the Boot BOM, so the catalog gets no new pins:
  - `answering-app`: `spring-boot-starter-validation`
  - Answering's `testFixtures`: Boot 4.2's MockMvc test support, plus `answering-api`, because `RestControllerAbstractTest` reads `ApiError`
  - Answering's `integrationTest`: `jakarta.validation-api`, for the test controller's constraints
  - `testImplementation` in both apps: `jakarta.persistence-api` and `spring-data-commons`, for the JPA and `Pageable` negative-test fixtures only
- Docs updated on the branch during proposal (design D13):
  - `CLAUDE.md`
  - `docs/plan/epics.md`
  - `docs/standards/coding-standards.md`, `testing-standards.md` §10, `backend-patterns-template.md`, `engineering-decisions.md` and `project-structure.md`
- Docs left for implementation: `testing-standards.md` §8, where `RestControllerAbstractTest` stops being "[future]" once it is built, and `docs/agents/learning.md`.
