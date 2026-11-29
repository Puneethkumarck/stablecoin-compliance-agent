# Tasks

Work on `feature/4-hexagonal-layout-archunit-and-error-format`. The integration tier needs Docker (OrbStack): check with `docker info`, and start it with `orb start`. Run Gradle with `DOCKER_HOST=unix://$HOME/.orbstack/run/docker.sock` (learnings).

## 1. Confirm and add dependencies

- [x] 1.1 From `spring-boot-dependencies-4.2.x.pom` and Maven Central, confirm (D11, D12):
  - the Boot 4.2 artifact for MockMvc auto-configuration (expected `spring-boot-starter-webmvc-test`) and the package of `@AutoConfigureMockMvc`
  - the Jackson 3 mapper type to read responses with
  - that `spring-boot-starter-validation`, `jakarta.validation-api`, `jakarta.persistence-api` and `spring-data-commons` are managed
  - that the Spring Boot Gradle plugin adds `-parameters` to `compileJava` in the deployables (D10). Check `./gradlew :answering:answering-app:compileJava --debug` or the plugin docs for 4.2

  Verify by recording each coordinate with the pom line it came from in the PR description notes.
- [x] 1.2 Add the dependencies from D12:
  - `answering-app` `implementation`: `spring-boot-starter-validation`
  - Answering `testFixturesApi`: the MockMvc test artifact
  - Answering `testFixturesImplementation`: `project(":answering:answering-api")`
  - Answering `integrationTestImplementation`: `jakarta.validation-api`
  - `testImplementation` in both apps: `jakarta.persistence-api` and `spring-data-commons`

  Verify:
  - `./gradlew :answering:answering-app:dependencies --configuration testFixturesCompileClasspath` shows `answering-api` and the MockMvc artifact, and `--configuration integrationTestCompileClasspath` shows `jakarta.validation-api`
  - no new catalog entries
  - `verifyModuleRules` passes in all four modules

## 2. Layer packages and ArchUnit rules (both deployables)

- [x] 2.1 Add `domain`, `application` and `infrastructure` packages, each with a `package-info.java` Javadoc, under `dev.stablecoin.agent.ingester` and `dev.stablecoin.agent.answering` (D8). Verify that `./gradlew compileJava` passes and that `*RootPackageTest` still passes.
- [x] 2.2 Unit (`src/test`), test-first. Write each deployable's negative tests (`*ArchitectureRulesTest`) with violating fixtures under `…archfixture.<case>` (D1). Cases:
  - a class directly in the fixture root that is not the main class
  - dependencies: domain → infrastructure, domain → application, application → infrastructure, infrastructure → application
  - domain → a Spring web class
  - domain → `jakarta.persistence` (`@Entity`)
  - a public adapter of a domain interface, and a public adapter whose superclass implements the domain interface (settles D5)
  - a non-violating domain class with `@Service`, `@Transactional` and a `Pageable` parameter
  - ingester only: a `@RestController`
  - the root-package rule applied to an empty class set (must fail, D7). Move that rule from `*RootPackageTest` into `ArchitectureRules` so both tests use one definition

  Each test asserts that the failure report names its fixture class (testing-standards §10). Verify they fail to compile or fail before 2.3.
- [x] 2.3 Write `ArchitectureRules` in each deployable (D1–D7):
  - the membership rule excluding `@SpringBootApplication`
  - the layered rule with optional layers
  - the domain Spring allowlist and the domain JPA rule
  - the adapter-visibility rule, using the D5 fallback predicate if the superclass case fails
  - ingester only: the no-controller rule

  Each empty-allowed rule calls `allowEmptyShould(true)`. Verify that `./gradlew :ingester:ingester-app:test :answering:answering-app:test --tests '*ArchitectureRulesTest'` passes.
- [x] 2.4 Unit (`src/test`): `*ArchitectureTest` applies every rule to the production classes, imported like `*RootPackageTest` (jar or directory). Verify it passes. Then temporarily add a public class in `ingester…infrastructure` implementing a `domain` interface, and a `@RestController` in the ingester. Confirm `./gradlew :ingester:ingester-app:check` fails on each, then remove them (spec: "a REST controller in the ingester fails the build").

## 3. Error codes

- [x] 3.1 Unit (`src/test`), test-first:
  - `ErrorCodes.code(2)` is `SCA-ANS-0002` in Answering
  - `code(51)` is `SCA-ING-0051` in the ingester
  - `code(0)`, `code(-1)` and `code(10000)` throw `IllegalArgumentException` in both

  Verify the tests fail before 3.2.
- [x] 3.2 Add Answering's `application/controller/ErrorCodes` (0001, 0002, 0050, with the reserved codes in a comment) and the ingester's `domain/exceptions/ErrorCodes` (the helper and the ranges only, with a Javadoc saying codes are for logs and failure events) (D8). Verify that 3.1 passes and that `*ArchitectureTest` still passes.

## 4. Answering's error format

- [x] 4.1 Unit (`answering-api` `src/test`), test-first: `ApiError` and `Detail` build with every field, checked with one recursive comparison (D9). Add the record, with no Spring or Jackson imports. Verify the test passes, and that `:answering:answering-api:check` passes, including the coverage and module rules.
- [x] 4.2 Write `RestControllerAbstractTest` in Answering's `testFixtures` (D11): `MockMvc`, `readResponse`, and the two `assertApiError` overloads. No `withRole()`. Verify by compiling `integrationTest`.
- [x] 4.3 Integration (`src/integration-test`), test-first: `GlobalExceptionHandlerIT` extends `RestControllerAbstractTest` and declares `ErrorProbeController` and `ProbeDomainException` as static nested classes, imported with `@Import` (D11). Cases:
  - the probe domain exception → 500 `SCA-ANS-0050` `Internal Server Error`, null details, body without "secret detail"
  - a blank `@NotBlank` body field (body-only method) → 400 `SCA-ANS-0001` `Invalid request content` with the field's message in `details.errors`
  - a `@Size` path variable that is too short → 400 `SCA-ANS-0001` with the path variable's name in `details.errors`
  - a `@Min` query parameter below the minimum → 400 `SCA-ANS-0001` with the query parameter's name in `details.errors`
  - a `@Size` header that is too long → 400 `SCA-ANS-0001` with the header's name in `details.errors`
  - a `@Valid` body and a constrained query parameter, both invalid → 400 `SCA-ANS-0001` with both keys in `details.errors`
  - a `@NotNull` return value that is null → 500 `SCA-ANS-0050` `Internal Server Error`
  - malformed JSON → 400 `SCA-ANS-0001` `Bad Request`
  - an unknown path → 404 `SCA-ANS-0002` `Not Found`
  - an `Accept: text/plain` request to a JSON endpoint → 406 with an empty body
  - the missing path variable → 500 `SCA-ANS-0050` `Internal Server Error`

  Verify the cases fail before 4.4, and that `AnsweringApplicationIT` does not see the probe's endpoints (its context has no `ErrorProbeController` bean).
- [x] 4.4 Add `GlobalExceptionHandler` extending `ResponseEntityExceptionHandler`, following the reference code in coding-standards §3.2 (D10). It overrides `handleMethodArgumentNotValid`, `handleHandlerMethodValidationException` and `handleExceptionInternal` (keeping the committed-response check), and has a catch-all `@ExceptionHandler(Exception.class)`. It logs every 5xx and unmapped exception at error level. If the real code has to differ from §3.2, update §3.2 in the same commit. Verify that `GlobalExceptionHandlerIT`, `AnsweringHealthIT` and `*ArchitectureTest` pass with `./gradlew :answering:answering-app:integrationTest :answering:answering-app:test`.

## 5. Docs

- [x] 5.1 The standards were updated during proposal (D13). After implementing:
  - align testing-standards §8 with what was built: mark `RestControllerAbstractTest` as built, document both `assertApiError` overloads and `readResponse`, and note that `withRole()` and `assertForbiddenApiError` arrive with security in E5
  - correct any D13 doc where the real code ended up different from it (handler, rules, test names)

  Verify that `grep -rn --include=*.md -E "@Validated|ConstraintViolation|AnalyzeClasses|ClientException|Jacksonized" CLAUDE.md docs | grep -v docs/research` shows only lines that state the new rules.
- [x] 5.2 Add any lesson from this ticket to `docs/agents/learning.md` under the matching heading, following its rules (for example, whether `implement(...)` follows superclasses). Verify the file still follows its own format.

## 6. Finish

- [ ] 6.1 Run `./gradlew spotlessApply` and commit any formatting changes. Verify that `./gradlew spotlessCheck` passes.
- [ ] 6.2 Run `./gradlew clean build`. Verify it passes and that the test reports include the new `ArchitectureTest`, `ArchitectureRulesTest`, `ErrorCodes`, `ApiError` and `GlobalExceptionHandlerIT` tests. Fix any build failure found, even if this change did not cause it.
- [ ] 6.3 Verify `git ls-files openspec/changes/4-hexagonal-layout-archunit-and-error-format/specs/build` lists `architecture-rules/spec.md` after committing (the `build/` ignore learning).

## Workflow follow-up

- Open the PR with `/create-pr`. The body says `Closes #4`. CI must pass `build`, the Compose smoke check and `evaluationTest`.
- Once review is done, run `/openspec-archive-change 4-hexagonal-layout-archunit-and-error-format` as the last commit on the branch.
