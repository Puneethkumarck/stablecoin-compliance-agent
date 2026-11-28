# Tasks

Test tiers used below:
- **functional-test:** a Gradle TestKit test in `build-logic`, run by `build-logic`'s `check`, which the root `check` includes (design D8)
- **integration-test:** a deployable's `src/integration-test`
- **unit:** a deployable's `src/test`

## 1. PRD §9 checks and version confirmation

- [x] 1.1 Run the pgvector check from design D11 in the scratchpad against `pgvector/pgvector:0.8.7-pg19`: `CREATE EXTENSION vector`, `extversion = 0.8.7`, an HNSW and an IVFFlat index, and an ordered `<=>` query. If any step fails, repeat on `0.8.7-pg18`. Verify by saving the psql transcript in the scratchpad and noting the PostgreSQL major to use.
- [x] 1.2 Run the throwaway Spring AI starter check from design D11 in the scratchpad (Boot 4.2.0, `spring-ai-bom` 2.1.0, the Anthropic and pgvector starters, a dummy API key, the pgvector container from 1.1). Verify that the context starts and `vector_store` exists, and note the resolved Anthropic Java SDK version. Nothing from this project is added to the repository.
- [x] 1.3 Re-confirm every version in design's Context table on Maven Central, the Gradle Plugin Portal or npm on the day of apply, and replace any that moved. Verify that none is a milestone, release candidate, beta or snapshot, and that each Boot-managed version matches `spring-boot-dependencies-4.2.0.pom`. Also confirm, from release notes, that ArchUnit 1.5.1 reads Java 25 class files and that `archunit-junit5` runs on the Boot-managed JUnit 6.1.3. If it does not, pick the version that does, before 6.2 depends on it.
- [x] 1.4 Update the PRD §9 versions table. Record:
  - the confirmed versions, with the check date, and every difference from the old table marked (TypeScript 7.0.2 on npm, with the 6-or-7 choice left to #9)
  - the PostgreSQL 19/18 outcome and how it was checked
  - the Spring AI starter result, marked as a throwaway, and the Anthropic SDK version
  - namastack as left to #5, and Bedrock as left to Stage 2
  - Tika and PDFBox as confirmed by E2, and Playwright by its later phase

  Rewrite the "To verify before building" list as outcomes. Verify against every scenario in `specs/build/dependency-versions/spec.md` about the PRD table.
- [x] 1.5 Update the placeholder versions in `docs/standards/tech-stack.md` §13 (drop the Lombok, Tika and PDFBox lines in favour of "Boot-managed" and "confirmed by E2" notes; and §4 if PostgreSQL falls back to 18) and in the ADR-001 snippet in `docs/standards/engineering-decisions.md`. Change the ADR-001 snippet to catalog aliases, with no inline versions. Verify that every version there now matches PRD §9.
- [x] 1.6 Update `docs/standards/testing-standards.md`. In §15, `evaluationTest` needs a real API key only once the Test set has Approved answers (E6), and runs with none before then. In §1, add the build-logic TestKit functional tests as a separate kind of test, outside the deployables' four source sets (design D8). Verify that neither section contradicts `specs/build/test-tiers/spec.md` or design D8.

## 2. Gradle skeleton

- [x] 2.1 Generate the Gradle 9.9.3 wrapper (`gradle wrapper --gradle-version 9.9.3 --distribution-type bin`) and commit `gradlew`, `gradlew.bat` and `gradle/wrapper/*`. Verify that `./gradlew --version` reports Gradle 9.9.3.
- [x] 2.2 Write `gradle/libs.versions.toml` per design D12, and `settings.gradle.kts` with:
  - the foojay resolver
  - `pluginManagement { includeBuild("build-logic") }`
  - the four modules
  - `rootProject.name`

  Verify that `./gradlew projects` lists exactly `ingester`, `ingester-api`, `answering` and `answering-api`.
- [x] 2.3 Now that the foojay resolver is configured, pin the daemon JVM with `./gradlew updateDaemonJvm --jvm-version=25` and commit `gradle/gradle-daemon-jvm.properties` (design D7). Verify that `./gradlew --version` reports a Java 25 daemon on a machine whose default JDK is 23.
- [x] 2.4 Create `build-logic` as an included build with the `kotlin-dsl` plugin (design D1 and D8):
  - its settings import the root catalog, and its dependencies are the Spring Boot, dependency-management and Spotless plugins from that catalog
  - **empty stub plugins** `sca.java-conventions`, `sca.api-library`, `sca.spring-boot-deployable` and `sca.module-rules`, filled in by groups 3 to 5
  - a `functionalTest` suite wired into its `check`, registered with `gradlePlugin { testSourceSets(...) }`, and given the resolved JDK 25 path as a system property
  - a reusable fixture-build helper that copies the real catalog into each fixture, with one smoke functional-test, `shouldApplyConventionsToEmptyFixture`, which applies the stub plugins

  Verify that `./gradlew :build-logic:check` runs it green, with no JDK download in the TestKit Gradle home.
- [x] 2.5 Add the root `build.gradle.kts`, which makes `check` depend on `gradle.includedBuild("build-logic").task(":check")`. If that does not resolve for a `pluginManagement`-only include, also include `build-logic` at the top level (design R9). Add a root `lombok.config` with `lombok.addLombokGeneratedAnnotation = true` and `config.stopBubbling = true`. Verify that `./gradlew check` runs the build-logic functional tests.

## 3. Java conventions: toolchain, Spotless, JaCoCo

- [x] 3.1 Write the functional-tests first:
  - `shouldCompileWithJava25`: the fixture build's compiled class has major version 69
  - `shouldFailCheckOnUnformattedJava`: names the file
  - `shouldPassCheckAfterSpotlessApply`

  Verify that they fail before 3.2.
- [x] 3.2 Implement `sca.java-conventions`: the Java 25 toolchain (D7), and Spotless with palantir-java-format, `removeUnusedImports` and `formatAnnotations` on `src/*/java/**/*.java` (D6). If a test fails on javac module access, apply the fix in design R8. Verify that the 3.1 functional-tests pass.
- [x] 3.3 Write the functional-tests first:
  - `shouldFailCheckWhenLineCoverageBelow80`
  - `shouldFailCheckWhenBranchCoverageBelow70`: full line coverage, one branch untested
  - `shouldPassCheckWhenCoverageMeetsThresholds`
  - `shouldPassCheckForModuleWithNoMeasurableClasses`: only an `*Application` class, and an `-api` module with no classes

  Verify that the threshold tests fail before 3.4.
- [x] 3.4 Add JaCoCo to `sca.java-conventions`. Pin the tool version from the catalog, verify per module at the `BUNDLE` level with line 0.80 and branch 0.70, exclude `**/*Application.class` and `**/*MapperImpl.class`, and wire it into `check` with an HTML and XML report (D5). If the empty-module test fails, add the `onlyIf` fallback from design R3. Verify that the 3.3 functional-tests pass.
- [x] 3.5 Following the owner's review on #26, make Spotless fail `check` on fully qualified type names (`shortenFullyQualifiedTypes`) as well as unused imports, and add Lombok to every source set so tests use `@SneakyThrows`. Then add `importOrder` after palantir-java-format to enforce the `coding-standards.md` §6.6 order (test `shouldOrderImportsAsCodingStandardsSection66`). Write the functional tests first: `shouldFailCheckOnFullyQualifiedTypeName`, `shouldFailCheckOnUnusedImport`, `shouldImportFullyQualifiedTypesOnSpotlessApply` and `shouldCompileLombokInEverySourceSet`. Verify that they pass and that the deployables' tests use `@SneakyThrows`.

## 4. Test tiers

- [x] 4.1 Write the functional-tests first:
  - `shouldRunEachTierWithItsOwnTask`: `integrationTest` runs only the integration test
  - `shouldShareTestFixturesWithEveryTier`
  - `shouldRunTestIntegrationAndBusinessTiersInBuild`
  - `shouldNotRunEvaluationTestInBuildOrCheck`
  - `shouldPassEmptyEvaluationTestWithoutApiKey`: the environment cleared of `*_API_KEY`
  - `shouldPassEvaluationTestWithSourcesButNoTests`
  - `shouldPassBuildWithEmptyTiers`

  Verify that they fail before 4.2.
- [x] 4.2 Implement `sca.api-library` (`java-library` and `java-test-fixtures`, with the `test` tier only) and `sca.spring-boot-deployable`, per design D3 to D5:
  - the Boot plugin, dependency management with the Boot BOM, `java-test-fixtures`, and the `integrationTest` and `businessTest` JVM test suites on `src/integration-test` and `src/business-test`
  - the suites' ordering, and `check` wiring both suites
  - coverage merged from all three tiers
  - an opt-in `evaluationTest` suite on `src/evaluation-test`, with `includeTags("evaluation")`, `failOnNoDiscoveredTests = false` and no lifecycle wiring

  Verify that the 4.1 functional-tests pass.
- [x] 4.3 Make the coverage verification of `sca.spring-boot-deployable` consume the execution data of the `test`, `integrationTest` and `businessTest` tasks, but not `evaluationTest`. Verify with a functional-test, `shouldCountIntegrationTestCoverage`: a class covered only by an integration test passes the threshold.
- [x] 4.4 Update `docs/standards/project-structure.md` §1 and §2 to the `build-logic` convention plugins and the JVM test suites, including `src/evaluation-test` in Answering (design D1 and D4). Verify that no snippet there still shows the root `subprojects {}` block or hand-wired `sourceSets`.

## 5. Module rules

- [x] 5.1 Write the functional-tests first, on a four-module fixture:
  - `shouldFailWhenIngesterDependsOnAnsweringApi`
  - `shouldFailWhenIngesterDependsOnAnswering`
  - `shouldFailWhenIngesterTestConfigurationDependsOnAnsweringApi`
  - `shouldFailWhenApiModulesDependOnEachOther`: both directions
  - `shouldFailWhenApiModuleDependsOnSpringBootDirectly`
  - `shouldFailWhenApiModuleGetsSpringBootTransitively`: through an external library that depends on a Boot module
  - `shouldAllowSpringBootBomInApiModule`: `platform(spring-boot-dependencies)` passes, while a Boot jar fails
  - `shouldStayConfigurationCacheCompatible`: `check --configuration-cache` runs twice and reuses the cache
  - `shouldPassForPermittedModuleGraph`

  Each failure asserts that the message names the module, the dependency and the rule. Verify that they fail before 5.2.
- [x] 5.2 Implement `sca.module-rules` (design D2): one rule table, and a per-module `verifyModuleRules` task applied by the module conventions and wired into each module's `check`. Its inputs are the module's declared project dependencies in every configuration and the resolved `-api` classpaths, with platform components exempt. Verify that the 5.1 functional-tests pass.

## 6. Modules and deployables

- [x] 6.1 Create `ingester-api` and `answering-api` with `sca.api-library` and no classes. Verify that `./gradlew :ingester-api:build :answering-api:build` passes.
- [x] 6.2 Write the tests first in `ingester`:
  - **integration-test:** `IngesterApplicationIT.shouldStartApplicationContext`, a context-load test on `@SpringBootTest`
  - **unit:** `IngesterRootPackageTest.shouldKeepEveryClassInRootPackage`, an ArchUnit rule that every class is in `dev.stablecoin.agent.ingester..`

  Then create the module with `sca.spring-boot-deployable`, `implementation(project(":ingester-api"))`, `spring-boot-starter`, ArchUnit from the catalog and `IngesterApplication` (D3). Verify that `./gradlew :ingester:build` passes and both tests run.
- [x] 6.3 Do the same in `answering`:
  - **integration-test:** `AnsweringApplicationIT.shouldStartApplicationContext`
  - **unit:** `AnsweringRootPackageTest.shouldKeepEveryClassInRootPackage`

  Then create the module with `implementation` on both `-api` modules, `spring-boot-starter`, the `evaluationTest` suite enabled and `AnsweringApplication`. Verify that `./gradlew :answering:build` passes and `./gradlew evaluationTest` succeeds with no tests and no API key.
- [x] 6.4 Confirm the acceptance criterion on a real module by hand: temporarily add `implementation(project(":answering-api"))` to `ingester`, and check that `./gradlew build` fails and names the dependency. Then revert it. Verify that the working tree is clean afterwards.
- [x] 6.5 Following the owner's review on #26, move to one folder per deployable: `ingester/{ingester-app,ingester-api}` and `answering/{answering-app,answering-api}` (design D1a). Update the module-rules table and its functional tests to the nested paths, add `shouldFailWhenIngesterApiDependsOnAnsweringApp`, and make settings fail on a missing module folder. Update `system-design.md` §5, `project-structure.md` and `CLAUDE.md`. Verify that `./gradlew build` runs each app module's `test` and `integrationTest`, and that hiding a module folder fails the build and names the module.

## 7. CI workflows

- [x] 7.1 Write `.github/workflows/ci.yml` and `.github/workflows/evaluation.yml` per design D9:
  - **`ci.yml`:** triggers on `push` and `pull_request`, with job `build`: wrapper validation, Temurin 25, setup-gradle, `./gradlew build`, and reports uploaded on failure
  - **`evaluation.yml`:** triggers only on `pull_request`, with job `evaluationTest` running `./gradlew evaluationTest`
  - both: `concurrency`, `permissions: contents: read`, action versions confirmed current, and a comment that the job names are required check names

  Verify that `actionlint` (run through its Docker image) reports no errors on both files.

## 8. Finish

- [x] 8.1 Run `./gradlew spotlessApply`. Verify that `git diff` afterwards contains only formatting.
- [x] 8.2 Run `./gradlew build` from a clean clone, with `--no-build-cache` and on a machine whose default JDK is not 25. Verify that it passes, including the functional-tests, Spotless, JaCoCo and the module rules, and that `evaluationTest` is not in the task list.
- [x] 8.3 Run `./gradlew evaluationTest` with no API key set. Verify that it passes.
- [x] 8.4 Re-read the ticket's acceptance criteria and tick each against its evidence: tasks 1.4, 5.x and 6.4, 3.x, 4.x and 6.3, and 6.2 and 6.3. The criteria about CI and the required check are ticked during the pull-request stage under Workflow follow-up. Verify that the PRD §9 change and the standards changes from 1.5, 1.6 and 4.4 are in the branch.

## Workflow follow-up

These steps happen after apply. They need the pushed branch and the pull request, which `/create-pr` opens at the owner's request (dev-flow step 6). They close the acceptance criteria "passes in GitHub Actions" and "is a required check".

- Independent agent review of this change against the ticket, the ADRs, the system design and the standards (dev-flow step 4), the owner's approval, then a commit of the change folder.
- **Pull request:** `/create-pr` pushes the branch and opens the pull request with `Closes #2`. Check that the push run shows `build` passing, and the pull-request runs show both `build` and `evaluationTest` passing. Check that no `evaluationTest` check, skipped or otherwise, appears on the push run.
- **Before going public** (design R1 and R7): run a secret scan over the full history, for example `gitleaks detect` through Docker, and list the distinct author emails with `git log --all --format='%ae' | sort -u`. Save both to the scratchpad and summarise them to the owner, together with the fork-secrets note in R7. Wait for the owner's explicit go-ahead.
- **The owner makes the repository public.** Check that `gh repo view --json visibility` reports `PUBLIC`.
- **Branch protection** (design D10): set the required checks `build` and `evaluationTest`, `strict: false`, `enforce_admins` as the owner confirmed, and `required_pull_request_reviews` and `restrictions` as explicit `null`. Check with `gh api repos/{owner}/{repo}/branches/main/protection`, and confirm that the pull request shows both checks as required.
- After the implementation review, archive with `/openspec-archive-change 2-gradle-build-and-ci` as the last commit on the branch.
