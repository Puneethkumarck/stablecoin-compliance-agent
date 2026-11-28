# Design

## Context

The repository has docs and no build. See proposal.md (Why) for the motivation and the specs under `specs/build/` for the required behaviour.

Constraints that shape the approach:

- **Local JDK:** the developer machine's default JDK is 23, so the Java 25 toolchain must be provisioned automatically. The installed Gradle is 9.4.1, but the build will use a pinned wrapper.
- **Versions confirmed on 2026-11-28:**

  | Component | Version | Source |
  |---|---|---|
  | Gradle | 9.9.3 | services.gradle.org; runs Java 25 to 27 |
  | Spring Boot | 4.2.0 | Maven Central |
  | `io.spring.dependency-management` | 1.1.7 | Plugin Portal |
  | Spring AI BOM and both starters | 2.1.0 | Maven Central |
  | Spotless Gradle plugin | 8.12.0 | Plugin Portal |
  | palantir-java-format | 2.103.0 | Maven Central |
  | foojay toolchain resolver | 1.0.0 | Plugin Portal |
  | JaCoCo | 0.8.16 | Maven Central; handles Java 27 class files |
  | MapStruct | 1.6.3 | latest stable; 1.7.0 is still beta |
  | ArchUnit | 1.5.1, as `archunit-junit6` | Maven Central. Reads Java 25 to 27 class files. `archunit-junit5` is built on JUnit Platform 1.14, while Boot 4.2 manages JUnit 6.1.3, so the JUnit 6 artifact is used |
  | WireMock standalone | 3.13.2 | latest stable; 4.0.0 is still beta |
  | pgvector image | `pgvector/pgvector:0.8.7-pg19` | Docker Hub tag exists |
  | React | 19.3.1 | npm |
  | TypeScript | 7.0.2 | npm latest; the PRD says 6.0 |

  Spring Boot 4.2.0 itself manages these: Lombok 1.18.48, Testcontainers 2.0.5, JUnit Jupiter 6.1.3, Spring Kafka 4.2.0, the Kafka client 4.4.0, Flyway 12.11.0, AssertJ 3.27.7, Mockito 5.24.0 and Awaitility 4.3.0.

- **The repository is private on GitHub Free.** The API returns 403 for both branch protection and rulesets. The owner decided on 2026-11-28 to make the repository public so that the checks can be made required.

## Goals / Non-Goals

**Goals:**
- Keep the conventions (toolchain, Spotless, JaCoCo, test tiers, module rules) in one place, so `ingester/build.gradle.kts` and its siblings hold only dependencies.
- Prove every "fails the build" criterion with a committed, repeatable test, not a one-off manual check.

**Non-Goals:**
- Formatting the Kotlin build scripts. Spotless covers Java only.
- Publishing artifacts, building container images or Gradle build scans.
- Gradle configuration-cache tuning beyond not breaking it.

## Decisions

### D1. Conventions live in a `build-logic` included build
`build-logic/` is an included build (`pluginManagement { includeBuild("build-logic") }`) with precompiled Kotlin convention plugins:

- **`sca.java-conventions`:** the toolchain, Spotless and JaCoCo. Applied to every module.
- **`sca.api-library`:** `java-library` plus `java-test-fixtures`. Used by `ingester-api` and `answering-api`.
- **`sca.spring-boot-deployable`:** the Spring Boot plugin, the dependency-management plugin, the test tiers (D4) and the coverage wiring (D5). Used by `ingester` and `answering`.
- **`sca.evaluation-test`:** the opt-in `evaluationTest` suite (D4). Used by `answering` only.
- **`sca.module-rules`:** the dependency rules (D2). Applied by each of the module conventions above, so every module checks itself.

The root `check` depends on `build-logic`'s own `check`, so `./gradlew build` also runs the plugins' tests (D8).

**How the plugins get versions.** Precompiled plugins in an included build get no generated `libs` accessor. There are two parts to this:
- **Plugin artifacts:** `build-logic/settings.gradle.kts` imports the root catalog (`versionCatalogs { create("libs") { from(files("../gradle/libs.versions.toml")) } }`), so `build-logic/build.gradle.kts` declares the Boot, dependency-management and Spotless plugin artifacts from it.
- **Tool versions:** inside the plugins, versions such as palantir-java-format, JaCoCo and ArchUnit are read at apply time from the consuming build's catalog, through `VersionCatalogsExtension.named("libs")`. A missing entry fails with a clear message.

The TestKit fixtures (D8) copy the real `gradle/libs.versions.toml` into each fixture build, so the fixtures test the pinned versions.

*Alternatives:* `buildSrc` works the same way but invalidates the whole build on any change, and is being deprecated in favour of included builds. A root `subprojects {}` block, as in `project-structure.md` §1, cannot be tested with Gradle TestKit and mixes concerns. This departs from the `project-structure.md` snippet in form only; the effect is the same.

### D1a. Each deployable is a folder with an app module and an -api module
Decided by the owner on 2026-11-28, during review of #26. The layout is:
```
ingester/   ingester-app/  (:ingester:ingester-app, Spring Boot)   ingester-api/  (:ingester:ingester-api)
answering/  answering-app/ (:answering:answering-app, Spring Boot) answering-api/ (:answering:answering-api)
```
- **Why:** each deployable is self-contained, which helps with ownership, CI path filters and a Dockerfile per deployable (#3). It also makes the one cross-folder dependency, `answering-app` → `ingester-api`, obvious.
- **Names:** the `-api` modules keep their deployable in the name, never just `api`. Two projects with the same name and group share Maven coordinates, and Gradle would merge them.
- **Parent folders:** `ingester` and `answering` are plain container projects with no build file.
- **Missing folders:** `settings.gradle.kts` fails when an included module has no `build.gradle.kts`, because Gradle otherwise configures a missing folder as an empty project that builds green.
- **ADR 0019** names four modules and two deployables. The deployable modules are now `ingester-app` and `answering-app` inside the deployable folders, which keeps the ADR's meaning, so the ADR is unchanged.

### D2. Module rules are a per-module task in `check`, driven by one rule table
`sca.module-rules` registers a `verifyModuleRules` task in each module, and that module's `check` depends on it. Running the check inside each module, rather than once from the root, keeps it compatible with the configuration cache: the task's inputs are the module's own declared project dependencies, captured when the module is configured, and providers over `incoming.resolutionResult.rootComponent` of its classpaths. The task never reaches into another project's model at execution time. A root-level task would either run before the subprojects are configured and see nothing, or read other projects at execution time, which the configuration cache forbids. The rule table holds the three rules from the spec: `ingester` must not depend on `answering` or `answering-api`, the `-api` modules must not depend on each other, and the `-api` modules must not depend on Spring Boot. The task checks two things:

- **Project dependencies:** it reads the declared project dependencies of every configuration in every module, so a forbidden dependency in a test configuration also fails.
- **Spring Boot in the `-api` modules:** it walks the resolved `compileClasspath` and `runtimeClasspath` (and the same classpaths of `testFixtures`), and fails on any component in the group `org.springframework.boot`, whether direct or transitive, **except platform (BOM) components** such as `spring-boot-dependencies`. The `-api` modules import that BOM with `platform(...)` to get their JUnit, AssertJ and, from #4, Jakarta Validation versions. The BOM only constrains versions and puts no Spring Boot classes on the classpath, so it is allowed. A Boot jar is not.

The task fails with every violation listed as `<module> → <dependency>: <rule>`.

*Alternatives:*
- **Checking in `afterEvaluate` at configuration time:** fails even `./gradlew help`, and is hostile to the configuration cache.
- **ArchUnit:** rejected by the epic, because a deployable's classpath can't contain the module it is forbidden to use.

### D3. The deployables carry only what an empty application needs to start
Each deployable gets `spring-boot-starter` for `main`, and `spring-boot-starter-test` for its test tiers.

The epic's dependency list (web, actuator, validation, JPA, Flyway, Kafka, namastack) arrives with the tickets that use it. JPA and Flyway cannot start without a database, and #3 brings the database. **Owner to confirm.**

The application classes are `dev.stablecoin.agent.ingester.IngesterApplication` and `dev.stablecoin.agent.answering.AnsweringApplication`, each with `@SpringBootApplication` and `main`. The `-api` modules have no classes yet.

"Both deployables start" is proved by one context-load test per deployable, in `src/integration-test`, because the testing standards keep Spring contexts out of the unit tier. #3 later moves these tests onto the shared Testcontainers base.

"Root packages" is proved by one ArchUnit rule per deployable, in `src/test`: every class lies in the deployable's root package. #4 adds the layer rules beside it. **Owner to confirm** this small overlap with #4. The alternative is to check the root package only by reviewing the code.

### D4. Test tiers use JVM Test Suites with kebab-case directories
The test tiers are declared with Gradle's JVM Test Suite plugin (`testing.suites`) rather than hand-wired `sourceSets` and `Test` tasks.

- **Suites:** `integrationTest`, `businessTest` and, in Answering only, `evaluationTest`. Each suite's sources are set to `src/integration-test/java`, `src/business-test/java` and `src/evaluation-test/java`, with matching `resources`. The suite names stay camelCase, so they match the task names in the standards, while the directories stay kebab-case as in CLAUDE.md and `testing-standards.md` §1.
- **Classpaths:** each suite depends on `project()` and `testFixtures(project())`, and uses JUnit Jupiter from the Boot BOM.
- **Order:** `check` depends on `integrationTest` and `businessTest`, with `integrationTest.shouldRunAfter(test)` and `businessTest.shouldRunAfter(integrationTest)`.
- **Evaluation:** `evaluationTest` is attached to no lifecycle task, filters on `@Tag("evaluation")`, and sets `failOnNoDiscoveredTests = false`. That property was confirmed to exist in the Gradle 9.9.3 DSL.
- **Empty tiers:** the other tiers keep Gradle's default. A tier with no sources is `NO-SOURCE` and passes, while a tier that has sources but finds no tests still fails, which catches a broken test filter.
- **`-api` modules:** these get only `test` and `testFixtures` (`project-structure.md` §4). They take test library versions from `platform(spring-boot-dependencies)` at the catalog's Boot version (see D2 for why the module rules allow it).
- **Running at the root:** `./gradlew evaluationTest` resolves by task name to `:answering:evaluationTest`.

**Assumed, owner to confirm:** `evaluation-test` exists only in Answering. It is an opt-in convention plugin, `sca.evaluation-test`, which Answering applies. The ticket lists it among the source sets without saying where, but the evaluation suite scores Answers, retrieval and the embedding model (system design §11, §16 and §19), and all of those live in Answering. The ingester makes no model calls.

*Alternative:* the `sourceSets { create(...) }` snippet in `project-structure.md` §2 works, but wires each classpath and task by hand, three times per module.

### D5. Coverage is verified per module from the three tiers
In each deployable, `jacocoTestCoverageVerification` merges the execution data of `test`, `integrationTest` and `businessTest`, and enforces the `BUNDLE` limits `LINE COVEREDRATIO ≥ 0.80` and `BRANCH COVEREDRATIO ≥ 0.70`. `check` depends on it. A merged HTML and XML report is produced alongside.

These are left out of the coverage count:
- `**/*Application.class`
- `**/*MapperImpl.class`, the generated MapStruct mappers
- Lombok-generated code: a root `lombok.config` sets `lombok.addLombokGeneratedAnnotation = true`, which JaCoCo filters

The `-api` modules apply the same verification to their `test` data.

**Found in apply:** JaCoCo's Gradle task skips verification when no test wrote execution data, so a module with code and no tests at all would have passed. The verification task therefore replaces that condition: it runs whenever classes remain after the exclusions, so untested code counts as 0%, and it skips only when no class is left to measure. The TestKit tests `shouldFailCheckWhenCodeHasNoTests` and `shouldPassCheckForModuleWithNoMeasurableClasses` prove both sides.

*Alternative:* a single root report aggregated across modules. It hides a poorly covered module behind a well covered one, and the standards state the thresholds per service.

### D6. Spotless with palantir-java-format, on every Java source set
`spotless { java { target("src/*/java/**/*.java"); shortenFullyQualifiedTypes(); removeUnusedImports(); palantirJavaFormat(<catalog version>); formatAnnotations() } }`. `shortenFullyQualifiedTypes()` (Spotless 8.x) rewrites a fully qualified type name as an import plus the simple name, so `spotlessCheck` fails on any FQN, following the owner's review on #26. It runs before palantir. `importOrder("\\#", "dev.stablecoin.agent|com||java|jakarta|org")` runs after palantir, which sorts imports alphabetically, and puts them in the `coding-standards.md` §6.6 order: static imports, a blank line, then one block of internal, `com`, other third-party (the empty prefix), `java`, `jakarta` and `org` imports. The `|` keeps them in one block, with no blank lines between the groups.

**Lombok in every source set:** `sca.java-conventions` adds Lombok as `compileOnly` and `annotationProcessor` to every source set (main, test fixtures and each test tier), at the version the Spring Boot BOM manages. Tests use `@SneakyThrows` instead of `throws` clauses (`coding-standards.md` §6.2). Spotless adds `spotlessCheck` to `check` itself. The target glob covers every source set, including `testFixtures` and the three test suites.

### D7. Java 25 toolchain, provisioned automatically
`settings.gradle.kts` applies `org.gradle.toolchains.foojay-resolver-convention` 1.0.0. That version is pinned inline, because settings plugins cannot read the version catalog. It is the one exception to "no inline versions", and it is recorded in PRD §9 and in a comment in the catalog. `sca.java-conventions` sets `languageVersion = 25` and no vendor, so a locally installed JDK 25 is used if there is one, and otherwise one is downloaded. CI installs Temurin 25 with `actions/setup-java`, so CI downloads nothing.

The Gradle daemon JVM is also pinned to 25, with `gradle/gradle-daemon-jvm.properties` generated by `./gradlew updateDaemonJvm --jvm-version=25`. Spotless runs palantir-java-format inside the daemon, so a daemon on the local JDK 23 and one on CI's 25 could otherwise parse or format differently. Gradle provisions the daemon JVM through the same foojay resolver.

### D8. Negative criteria are proved by Gradle TestKit tests in `build-logic`
`build-logic` has a `functionalTest` suite. Each test writes a small fixture build to a temporary directory, applies the convention plugins with `withPluginClasspath()`, runs Gradle and asserts the outcome:

| Test | Expected outcome |
|---|---|
| `ingester` depends on `answering-api` | build fails, message names it |
| `ingester` depends on `answering` | build fails |
| an `-api` module depends on the other `-api` module | build fails |
| an `-api` module depends on a Spring Boot module, directly and transitively | build fails |
| the real module graph | passes |
| an unformatted Java file | `check` fails |
| a class with an untested method | `check` fails on line coverage |
| a class with an untested branch only | `check` fails on branch coverage |
| skeleton modules | `check` passes |
| `build` | does not run `evaluationTest` |
| empty `evaluationTest`, with no API key in the environment, and with a non-test source file present | passes |

`build-logic` declares `gradlePlugin { testSourceSets(sourceSets["functionalTest"]) }` so `withPluginClasspath()` finds the plugin-under-test metadata. The fixture builds must not download JDK 25 again in TestKit's separate Gradle home. The `functionalTest` task passes the path of the JDK 25 installation that the main toolchain resolved, as a system property, and each fixture's `gradle.properties` sets `org.gradle.java.installations.paths` to it with `auto-download=false`.

**Owner to confirm.** This adds roughly one to two minutes to `./gradlew build`.

*Alternatives:*
- **A CI-only negative step:** a step that edits a build file, expects failure and reverts. It only runs in CI, and it is fragile.
- **Checking once by hand during apply:** leaves nothing that catches a rule that later stops working, against the epic's "each rule has a committed negative test" principle.

### D9. CI is two workflows with stably named jobs
`.github/workflows/ci.yml` runs `on: push` (all branches) and `on: pull_request`.

**Job `build`:**
1. checkout
2. `gradle/actions/wrapper-validation`
3. `actions/setup-java` (Temurin 25)
4. `gradle/actions/setup-gradle` for caching
5. `./gradlew build`
6. upload the test and coverage reports on failure

**Job `evaluationTest`** (in `evaluation.yml`): the same setup, then `./gradlew evaluationTest`. It has no secrets until E6.

**Other settings:**
- `concurrency` cancels superseded runs of the same ref.
- Permissions are `contents: read`.
- Action versions are pinned to a major tag that is confirmed current when the workflow is written.
- A pull request from a branch in this repository runs `build` twice, once for the push and once for the pull request. The ticket asks for both, and the cost is small at this size.

**`evaluationTest` lives in its own workflow,** `.github/workflows/evaluation.yml`, triggered only `on: pull_request`. If it were a job in `ci.yml` behind an `if:`, every push run would report a *skipped* `evaluationTest` check on the same commit, and GitHub counts a skipped job as satisfying a required check. A separate workflow never creates that check run on a push.

The job names `build` and `evaluationTest` are the required check names. Renaming either one breaks branch protection, so a comment in each workflow says so. Later workflows, such as the web app's in #9, must use different job names, or the required check becomes ambiguous.

### D10. Required checks via branch protection, after the repository is public
**The owner makes the repository public.** The apply step does not do it. Before that, a scan of the full git history confirms no secrets are committed; the scan, the commit-email check and the sequencing are the subject of R1.

**Branch protection:** after that, `gh api -X PUT repos/{owner}/{repo}/branches/main/protection` sets these:
- `required_status_checks: { strict: false, checks: [{context: "build"}, {context: "evaluationTest"}] }`
- `enforce_admins: true`, so the spec's "not mergeable by anyone" holds for the owner too. **Owner to confirm.** Setting it to `false` would let an admin merge past a failing check, and the spec would then have to say so.
- `required_pull_request_reviews: null` and `restrictions: null`, sent explicitly, because the endpoint returns 422 when they are left out

This runs after the workflow has reported both checks at least once, on this change's pull request, so the names are known to match.

### D11. The PRD §9 checks use real containers, in the scratchpad
**pgvector on PostgreSQL 19:**
1. `docker run pgvector/pgvector:0.8.7-pg19`.
2. In psql: `CREATE EXTENSION vector`, then confirm `SELECT extversion FROM pg_extension WHERE extname='vector'` returns `0.8.7`.
3. Create a `vector(3)` column, an HNSW index and an IVFFlat index, insert three rows, and run an ordered `<=>` query.

If all of that passes, the project uses 19. If anything fails, repeat with `0.8.7-pg18` and record why the project uses 18.

**Spring AI starters:** a throwaway Gradle project in the scratchpad, never in the repository, built on:
- Boot 4.2.0
- `spring-ai-bom` 2.1.0
- `spring-ai-starter-model-anthropic` and `spring-ai-starter-vector-store-pgvector`
- the PostgreSQL driver

The app starts with a dummy `spring.ai.anthropic.api-key`, against the pgvector container, with `spring.ai.vectorstore.pgvector.initialize-schema=true`. Success means the context starts and the `vector_store` table exists. No model call is made. Record the resolved Anthropic Java SDK version too.

### D12. Catalog scope: pin what is used, plus what the epic asks to confirm
`gradle/libs.versions.toml` holds:
- the plugins: Spring Boot, dependency management, Spotless, foojay
- palantir-java-format, the JaCoCo tool version and Spring AI
- MapStruct, ArchUnit and WireMock, which the epic lists for confirmation

Boot-managed libraries (Lombok, Testcontainers, JUnit, Kafka, Flyway) take their versions from the Boot BOM and are not repeated in the catalog. They are recorded in PRD §9 for visibility, and the `tech-stack.md` §13 snippet drops its Lombok line in favour of a "Boot-managed" note.

Tika, PDFBox and Playwright stay in the PRD table and are marked there as confirmed by the epic that first uses them: E2 for Tika and PDFBox, and a later phase for Playwright. They are removed from the `tech-stack.md` §13 snippet until then.

Two versions are recorded but not pinned here:
- **namastack:** left to #5.
- **React and TypeScript:** recorded in PRD §9 but pinned in `package.json` by #9. TypeScript 7.0.2 is now the npm latest, against the PRD's "6.0; 7 not confirmed released". The PRD note is updated, and the choice between 6 and 7 is left to #9.

The placeholder snippets in `tech-stack.md` §13 (MapStruct 1.6.3, Lombok 1.18.36, WireMock 3.10.0, ArchUnit 1.3.0) and in `engineering-decisions.md` ADR-001 (dependency-management 1.1.6, declared inline) are updated to the confirmed versions, and the ADR-001 snippet is changed to use catalog aliases.

Other standards updates in this change:
- `project-structure.md` §1 and §2 are updated to the convention plugins and test suites (D1, D4).
- `testing-standards.md` §1 gains the build-logic functional tests (D8) as a separate kind of test, outside the deployables' four source sets.
- `testing-standards.md` §15 gains the qualification that the key is needed only once the Test set has Approved answers (E6).

## Risks / Trade-offs

- **[R1] Making the repository public also publishes the commit history, including author emails.** → Before the owner flips visibility, list the distinct author emails in history (`git log --format='%ae' | sort -u`) and scan for secrets. Point out that a GitHub noreply address only protects future commits. The owner decides whether to rewrite history; this plan does not.
- **[R2] TestKit fixture builds are slow or flaky on network access** (Spotless and the Boot plugin resolve from remote repositories). → Share one fixture template, keep the scenarios few, and run them in `build-logic`'s `check` so a failure is clearly a build-logic failure. If they prove too slow, move them to a CI-only task, with the owner's agreement.
- **[R3] The JaCoCo empty-module behaviour differs from what D5 assumes.** This happened (see D5): verification is now conditioned on classes to measure, not on execution data.
- **[R4] Boot 4.2 renamed or split a starter.** Boot 4 modularised its starters. → Each starter name is resolved in the build before tasks.md is treated as done. A missing artifact is a build failure, not a silent change.
- **[R5] The `push` plus `pull_request` triggers run the build twice for in-repo pull requests.** → Accepted, because the ticket asks for both. It can be revisited if CI minutes matter once the repository is public, which makes Actions free.
- **[R6] A skipped job silently satisfies a required check.** → `evaluationTest` is in a workflow that only runs on pull requests (D9), so no skipped run is ever reported. The required list does not include the Compose smoke step until #3 adds it.
- **[R8] palantir-java-format uses javac internals,** which may need `--add-exports` on JDK 25 depending on the Spotless version. → Task 3.2's functional tests run Spotless on the pinned daemon JVM. If they fail on module access, add the exports to `org.gradle.jvmargs` in `gradle.properties`.
- **[R9] `gradle.includedBuild("build-logic")` may not resolve** when the build is included only through `pluginManagement { includeBuild }`. → Task 2.4 verifies it. The fallback is to also `includeBuild("build-logic")` at the top level of `settings.gradle.kts`.

- **[R7] A public repository with a pull-request-triggered evaluation job.** From E6, `evaluationTest` needs a paid model API key as a secret. GitHub does not pass secrets to pull requests from forks, so a fork's evaluation check would fail. A workflow that did pass them (`pull_request_target`) would expose the key to untrusted code. → No change now, because the job needs no secret until E6. E6 must decide how forks are handled, for example evaluation only for same-repository pull requests, with fork pull requests re-run by a maintainer. The owner should note this before making the repository public.

## Migration Plan

This is a greenfield build, so there is nothing to migrate. To roll back, revert the pull request and remove branch protection with `gh api -X DELETE .../branches/main/protection`. Returning the repository to private is the owner's call.
