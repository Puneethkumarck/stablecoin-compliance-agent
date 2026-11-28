# Design

## Context

See proposal.md for why. Today each deployable has only its main class in its root package, an ArchUnit root-package test (`*RootPackageTest`) that imports the production classes from the module's jar or class directory, and `FullContextIntegrationTest` with static Testcontainers in `testFixtures`. ArchUnit 1.5.1 (`archunit-junit6`) is already in each app module's `testImplementation`. `answering-api` is a plain `java-library` that the module rules keep free of Spring Boot, and `answering-app` depends on it through `implementation`, which its `testFixtures` cannot see at compile time. Neither app has JPA or Bean Validation. Lombok is in every source set. The ingester has `spring-boot-starter-webmvc` only so that actuator can serve its management port (#3 design D9), so web annotations are on its classpath and nothing but a rule stops a controller.

## Goals / Non-Goals

**Goals:**
- Layering mistakes fail `./gradlew check` locally and in CI, from the first class that makes one.
- Each rule is shown to still fire, so a rule that silently matches nothing is caught.
- Answering's first endpoint (E3) gets the error format for free.

**Non-Goals:**
- Real domain exceptions or 4xx domain mappings (E4 onwards), and security errors (E5).
- A shared rules module: each deployable keeps its own copy (D2).
- Error responses for requests that fail before Spring MVC, such as in a servlet filter.

## Decisions

### D1. One rules class per deployable, run against two class sets

Each deployable gets an `ArchitectureRules` class in `src/test`. It builds every rule from a base package (`static ArchRule domainDependsOnNothing(String base)` and so on). Two plain JUnit tests use it:
- `*ArchitectureTest` checks each rule against the **production classes**, imported the same way `*RootPackageTest` does (jar or class directory, per the learnings note on `importJar`). It uses base `dev.stablecoin.agent.<deployable>`.
- `*ArchitectureRulesTest` (the negative tests) checks each rule against **test-only violating classes** under `dev.stablecoin.agent.<deployable>.archfixture.<case>.{domain,application,infrastructure}`, with base `…archfixture.<case>`. Each case imports only its own classes and asserts that `rule.evaluate(classes)` reports a violation naming the violating class. Cases that must not violate (the allowed Spring imports) assert no violation.

The fixtures live in their own package tree and only in `src/test`, so they never reach the production import, and the production check never sees them.

**Departs from testing-standards §10**, which shows `@AnalyzeClasses`. `@AnalyzeClasses` imports the test classpath too, so the fixtures would break the real check, or need an `ImportOption` to exclude them, which is the same split done less explicitly. Task 5.1 updates §10 to the style used here.

### D2. Rules are duplicated in each deployable, not shared

The two rule classes are near copies. The ingester's adds the no-controller rule. There is no shared domain module (ADR 0019), and a shared test-fixtures module just for ArchUnit would need its own module rules for about a hundred lines. **Owner to confirm.** If the copies start to drift, a `build-logic`-style shared test library is the fallback.

### D3. Layer membership and the dependency direction

- **Membership:** `classes().should().resideInAnyPackage(<base>.domain.., <base>.application.., <base>.infrastructure..).orShould().beAnnotatedWith(SpringBootApplication.class)`. The main class is part of the checked set, so the rule never matches nothing and needs no `allowEmptyShould`. A rule that excluded the main class instead would match nothing until `ErrorCodes` exists, because javac writes no `package-info.class` for a Javadoc-only `package-info.java`. **Owner to confirm:** the rule is not in the ticket. It enforces the ticket's "packages under each root" line and was added after the first review.
- **Direction:** `Architectures.layeredArchitecture().consideringOnlyDependenciesInLayers().withOptionalLayers(true)`, with application and infrastructure each allowed to access only the domain, and the domain allowed to access no layer (testing-standards §10, main form). So application → infrastructure, infrastructure → application, domain → application and domain → infrastructure are all violations, and each gets a negative test.

Spring wires adapters into handlers through the domain ports by component scan, so configuration in `application/config` never needs to name an adapter. If it ever does, the rule says so and the design is revisited. `withOptionalLayers(true)` makes an empty layer acceptable. It is the layered rule's equivalent of `allowEmptyShould`.

### D4. The domain's Spring and JPA rules

- No class in `..domain..` depends on `org.springframework..` outside `org.springframework.stereotype..`, `org.springframework.transaction..` and `org.springframework.data.domain..`.
- No class in `..domain..` depends on `jakarta.persistence..` (added by the owner during proposal, testing-standards §10 rule 3).

Lombok, the JDK, Jakarta Validation and the `-api` records stay allowed in the domain.

**Departs from testing-standards §10**, whose rule 4 allows only `stereotype` and `transaction`. The ticket and CLAUDE.md also allow `data.domain` (paging and sorting types for query ports). Task 5.1 updates §10. The JPA fixture needs `jakarta.persistence-api` on each app's `testImplementation` only (D12). Production gets no JPA.

### D5. What counts as an adapter

An adapter is a class in `..infrastructure..` that implements an interface declared in `..domain..`, matched with ArchUnit's `implement(...)` predicate. The rule is that such classes are not public. This follows the definition in CLAUDE.md ("Adapters are package-private and reached only through their port") without relying on a naming suffix or a Spring stereotype. JPA entities, Spring Data interfaces and external response models implement no domain interface, so they may stay public. **Owner to confirm.** An alternative is to match `@Repository`/`@Component` classes in infrastructure, but that would also catch configuration-only beans.

It has not been confirmed that `implement(...)` follows interfaces inherited through a superclass. A negative-test fixture whose superclass implements the port settles it (task 2.2). If it does not follow them, the rule uses `JavaClass.getAllRawInterfaces()` through a custom `DescribedPredicate` instead.

### D6. No REST controllers in the ingester

No class in the ingester may be meta-annotated with `org.springframework.stereotype.Controller` or annotated with `@ControllerAdvice`/`@RestControllerAdvice`. The meta-annotation catches `@RestController` and `@Controller` with one check. Actuator's own endpoints are framework classes outside the ingester's packages, so they are untouched. This rule lives only in the ingester's rules class. The acceptance criterion "a `@RestController` in the ingester fails the build" is proved by the negative test with a test-only `@RestController`. A production one would fail `test`, which `check` runs. Functional `RouterFunction` beans are not caught (proposal, "Not in this change").

### D7. Empty rules are allowed per rule

Every rule that can match no classes today calls `.allowEmptyShould(true)` on itself: the domain Spring and JPA rules, the adapter rule and the no-controller rule. There is no `archunit.properties` with `archRule.failOnEmptyShould=false`, so the root-package rule from #2, the membership rule and any future rule stay strict unless they opt in. A negative test shows the root-package rule still fails on an empty class set. The layered rule handles empty layers through `withOptionalLayers(true)` (D3).

### D8. Where the packages and ErrorCodes live

- Each layer package gets a `package-info.java` with a one-line Javadoc saying what goes there, so the package exists in the source tree before it holds code.
- Answering: `application/controller/ErrorCodes` and `application/controller/GlobalExceptionHandler` (project-structure §3).
- Ingester: `domain/exceptions/ErrorCodes`, beside its future domain exceptions (ticket). Domain exceptions still carry no code (coding-standards §2.6). The ingester's codes are for its logs and failure events. The class holds the `code(int)` helper and the numbering ranges in a comment, and no constants yet. Its first code arrives with the first failure it names (#5's fetch failure). Defining codes that nothing uses would only be guesses. **Owner to confirm.** The alternative is to copy Answering's list now.
- Both `code(int)` helpers reject numbers outside 1–9999 with `IllegalArgumentException`. coding-standards §2.6 checks only the upper bound, and `code(-1)` would otherwise read `SCA-ANS--001`.

Answering's constants for #4: `BAD_REQUEST_CODE` (0001), `NOT_FOUND_CODE` (0002) and `INTERNAL_ERROR_CODE` (0050). The other codes in coding-standards (0003 forbidden, 0006 idempotency, 0007 conflict, 0051 external service) are reserved in a comment and added with the epics that raise them.

### D9. ApiError is a plain record in answering-api

`dev.stablecoin.agent.answering.api.model.common.ApiError`: `@Builder record ApiError(String code, String status, String message, Detail details)` with `@Builder record Detail(String documentLink, Map<String, List<String>> errors)` (coding-standards §7.4). `status` is the reason phrase as a `String`, so the record needs no Spring `HttpStatus`, and the module rules stay green. There are no Jackson annotations. A null `details` is serialized as `null`, which the spec allows. That avoids adding Jackson to the contract module or a global inclusion setting that would affect every response.

### D10. GlobalExceptionHandler extends ResponseEntityExceptionHandler

`@RestControllerAdvice class GlobalExceptionHandler extends ResponseEntityExceptionHandler`:
- `handleExceptionInternal` is overridden, so every Spring MVC exception the base class knows about keeps the status the base class picked. The body becomes an `ApiError` with the reason phrase as the message, and the code:
  - `SCA-ANS-0002` for 404
  - `SCA-ANS-0001` for any other 4xx
  - `SCA-ANS-0050` for any 5xx (`MissingPathVariableException`, `HttpMessageNotWritableException`, `AsyncRequestTimeoutException`), which is logged at error level

  The override keeps two base-class behaviours: when the response is already committed, it returns `null` and writes no body, and for a 5xx it sets `WebUtils.ERROR_EXCEPTION_ATTRIBUTE` so that observability tags the exception.
- `handleMethodArgumentNotValid` is overridden: 400, `SCA-ANS-0001`, `Invalid request content`, and `details.errors` grouping field path → messages (field errors, then object-level errors under the object name). Spring raises it when the only validation on a method is `@Valid` on a body.
- `handleHandlerMethodValidationException` is overridden. Spring raises it under built-in method validation, which applies as soon as any parameter (or the return value) carries a constraint, and which then also reports the body's errors.
  - `isForReturnValue()` → handled like a framework 5xx: 500 `SCA-ANS-0050`, logged.
  - Otherwise 400 `SCA-ANS-0001`, `Invalid request content`. `details.errors` holds a `@Valid` object's errors (`ParameterErrors`) by field path, and other parameters' errors by their request name. Cross-parameter constraints are not used, so their results are not mapped yet. The first one adds the mapping and a test.
  - The request name comes from the `@PathVariable`, `@RequestParam` or `@RequestHeader` annotation, read with `MergedAnnotations` so that `@RequestParam("q")` (which sets `value`, not `name`) resolves to `q`. Otherwise it falls back to the Java parameter name. That needs `-parameters`, which the Spring Boot Gradle plugin sets on every `JavaCompile` task (`sca.spring-boot-deployable` applies the plugin). Task 1.1 confirms it.
- `@ExceptionHandler(Exception.class)` → 500, `SCA-ANS-0050`, `Internal Server Error`. The exception is logged at error level.

The 404/4xx/5xx code choice was confirmed by the owner. **Owner to confirm:** a return-value violation is a 500, not a 400. It is the server's own defect, and Spring itself reports it as 500. It is not in the ticket.

*Security exceptions:* the catch-all would answer `AccessDeniedException` with 500. Nothing uses method security until E5, which maps `AccessDeniedException` (403 `SCA-ANS-0003`) and `AuthenticationException` (401) first. The reference code in coding-standards §3.2 carries that note.

*Why extend the base class:* a catch-all `Exception` handler on its own would turn Spring's normal 404 and 405 into 500. Listing each framework exception by hand would miss ones added in later Spring versions.

*Why reason phrases for framework errors:* messages such as an unreadable body's include Jackson parser detail. CLAUDE.md and coding-standards say to sanitize, and the reason phrase is enough for a client.

*Built-in validation (owner decision):* Spring Framework 7 validates controller methods itself. A class-level `@Validated` would move validation into an AOP proxy, which throws `ConstraintViolationException`, and the catch-all would make that a 500. So controllers never carry it, and `ConstraintViolationException` needs no mapping. CLAUDE.md and coding-standards §3.1 say so. `@Validated(Group.class)` on a single body parameter stays allowed for validation groups.

The handler code in coding-standards §3.2 is the reference implementation.

### D11. RestControllerAbstractTest and the handler test

- `RestControllerAbstractTest` in Answering's `testFixtures` extends `FullContextIntegrationTest` with `@AutoConfigureMockMvc`. It provides `MockMvc`, `assertApiError(MvcResult, HttpStatus, String code, String message)` (expected object + one recursive comparison, ignoring `details.documentLink`), `assertApiError(…, Map<String, List<String>> errors)` for validation, and `readResponse(MvcResult, Class<T>)` using the context's Jackson mapper. `withRole()` waits for E5.
- `GlobalExceptionHandlerIT` (`src/integration-test`) declares `ErrorProbeController` as a **static nested class** and imports it with `@Import`. `@SpringBootApplication` scans the whole test classpath under `dev.stablecoin.agent.answering`, so a top-level test controller would join every other test context. Boot's `TestTypeExcludeFilter` excludes classes nested in test classes, so only this test's context gets the probe. The nested `ProbeDomainException` is a plain `RuntimeException`. Endpoints:
  - one throws `ProbeDomainException("secret detail")`
  - one takes a `@Valid` body with a `@NotBlank` field and nothing else, so it raises `MethodArgumentNotValidException`
  - one has a `@Size`-constrained `@PathVariable`
  - one has a `@Min`-constrained `@RequestParam`
  - one has a `@Size`-constrained `@RequestHeader`
  - one has a `@Valid` body plus a constrained `@RequestParam`, so both errors arrive in one `HandlerMethodValidationException`
  - one declares `@NotNull` on its return type and returns `null`, for the return-value 500
  - one takes a typed body, for the malformed-JSON case
  - one declares a `@PathVariable` that its mapping does not provide, for the web-layer 500

  The 404 case calls an unmapped path.
- Boot 4.2 moved MockMvc auto-configuration into its own module. The exact artifact (expected `spring-boot-starter-webmvc-test`, module `spring-boot-webmvc-test`) and the package of `@AutoConfigureMockMvc` are confirmed from `spring-boot-dependencies-4.2.x.pom` before writing the base class (task 1.1).

### D12. Dependencies

All are Boot-managed, so the catalog gets no pin:
- `answering-app` `implementation`: `spring-boot-starter-validation`.
- Answering `testFixturesApi`: the MockMvc test artifact (1.1).
- Answering `testFixturesImplementation`: `project(":answering:answering-api")`. `RestControllerAbstractTest` reads `ApiError`, and `implementation` does not reach `testFixtures` at compile time. This is the same trap as the #3 learning on test suites.
- Answering `integrationTestImplementation`: `jakarta.validation:jakarta.validation-api`, for the probe's `@Valid`, `@NotBlank`, `@Size`, `@Min` and `@NotNull`. The starter's API reaches that suite only at runtime.
- `testImplementation` in both apps: `jakarta.persistence:jakarta.persistence-api`, for the JPA negative-test fixture, and `org.springframework.data:spring-data-commons`, for the allowed-Spring fixture's `Pageable`. Neither app has them, because `starter-jdbc` brings only spring-jdbc and spring-tx.

`answering-api` does not get `jakarta.validation-api` yet. It arrives with the first request DTO (E3/E4).

### D13. The standards are updated in this change

The owner asked for no gap between the docs and this change. These docs are edited on the branch during proposal and are part of the PR:
- `CLAUDE.md`: controllers never use a class-level `@Validated`. It gains a **Validation** house rule, the exceptions rule says only Answering has a handler, and error codes run 1–9999 with their locations.
- coding-standards:
  - §2.6: the range check and where each `ErrorCodes` lives
  - §3.1: the built-in validation rules
  - §3.2: the handler, rewritten to the D10 shape as the reference implementation
  - §7.1: which exception each kind of failure raises
  - the layer table and the checklist
- testing-standards §10: the plain JUnit rules with a fixtures tree (D1), the rule table including membership, `data.domain` and JPA, and the empty-rule policy (D7). Also the §14 table row that named `@AnalyzeClasses`.
- backend-patterns-template:
  - §5: no class-level `@Validated`
  - §6: `ApiError` in `answering-api` as a plain record (D9), the handler, and plain domain exceptions with a retryability marker interface instead of the `ClientException`/`ErrorCode` hierarchies. Those put `HttpStatus` in the domain, which D4 forbids.
  - §7.1: built-in validation
  - §8: adapters and services throw domain not-found exceptions instead of JPA's `EntityNotFoundException`, which the handler would make a 500
  - §14.6: the handler test through MockMvc
  - the annotation tables
- engineering-decisions ADR-008, retitled "Exception Hierarchies (Not Used)" (codes are assigned in the handler), and ADR-009 (the plain record, no `@Jacksonized`/`@NotNull`).
- testing-standards §8: the forbidden assertion uses the `SCA-ANS-0003` code constant instead of the numeric status.
- project-structure: the ingester has no controller package, and its `ErrorCodes` is in `domain/exceptions/`.
- epics.md: E1's handler is in Answering only.

Left for implementation: testing-standards §8 (`RestControllerAbstractTest` built) and `docs/agents/learning.md`.

## Risks / Trade-offs

- [The adapter rule (D5) misses an adapter that implements its port through a superclass] → A negative test with exactly that fixture settles it (task 2.2), and D5 names the fallback predicate.
- [`@RestControllerAdvice` also applies to actuator's MVC-based endpoints on Answering's server port] → The health integration tests from #3 already run against the same context. The spec adds a scenario that health still reports `UP`.
- [Coverage gate: `answering-api` gains its first class, and JaCoCo fails a module with code but no execution data (learnings)] → `ApiError` gets a unit test in `answering-api`. Lombok's builder is `@Generated` and excluded.
- [A controller copies class-level `@Validated` from older examples, and parameter violations become 500s] → every doc that showed it is updated in this change (D13), and CLAUDE.md states the rule. A future ArchUnit rule could ban it if it recurs.
- [Request names fall back to Java parameter names without `-parameters`] → task 1.1 confirms the Boot plugin sets it. The path-variable test case would show a wrong key.
- [The ingester's empty `ErrorCodes` looks unfinished] → Its Javadoc says codes are added with the first failure that uses one. The `code(int)` unit test keeps it covered.
- [Duplicated rule classes drift (D2)] → Both negative-test suites cover the same shared rules, and a reviewer sees both files in one PR.
- [The `build/` ignore rule drops `openspec/changes/4-*/specs/build/` from the commit (learnings)] → Task 6.3 checks `git ls-files`.

## Migration Plan

None. Nothing is deployed yet, and the change adds code without moving existing classes. The existing root-package tests stay. Rollback is reverting the branch.
