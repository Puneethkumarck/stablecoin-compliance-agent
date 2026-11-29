# build/quality-gates Specification

## Purpose

Defines the checks every Java module must pass before the build succeeds: one Java version for every machine and CI, enforced formatting, and minimum test coverage.

## Requirements

### Requirement: Java 25 everywhere
Every Java module SHALL compile and run its tests with Java 25, whatever JDK the developer's machine or the CI runner has installed by default.

#### Scenario: Developer machine with a different JDK
- **WHEN** `./gradlew build` runs on a machine whose default JDK is not 25
- **THEN** the build still compiles and tests with Java 25 and succeeds

### Requirement: Formatting is enforced by check
`check` SHALL fail when any Java source file in any module, in any source set, is not formatted with palantir-java-format, refers to a type by its fully qualified name instead of an import, has an unused import, or orders its imports differently from the coding standards. A separate command SHALL fix all of these.

#### Scenario: Unformatted source fails check
- **WHEN** a Java file that palantir-java-format would change is committed and `./gradlew check` runs
- **THEN** `check` fails and names the file

#### Scenario: Fully qualified type name fails check
- **WHEN** a Java file refers to a type by its fully qualified name instead of importing it, and `./gradlew check` runs
- **THEN** `check` fails and names the file

#### Scenario: Unused import fails check
- **WHEN** a Java file has an import it never uses, and `./gradlew check` runs
- **THEN** `check` fails and names the file

#### Scenario: Imports out of the standard order fail check
- **WHEN** a Java file's imports are not ordered as the coding standards require (static imports, a blank line, then internal, `com`, other third-party, `java`, `jakarta` and `org` imports), and `./gradlew check` runs
- **THEN** `check` fails and names the file

#### Scenario: Formatting can be applied
- **WHEN** a developer runs `./gradlew spotlessApply` and then `./gradlew check`
- **THEN** the formatting check passes, with fully qualified type names replaced by imports, unused imports removed and imports in the standard order

### Requirement: Coverage thresholds are enforced by check
`check` SHALL fail when a module's production code has less than 80% line coverage or less than 70% branch coverage. Coverage SHALL count the unit, integration and business test tiers, but not the evaluation suite.

#### Scenario: Line coverage below threshold
- **WHEN** a module's tests cover less than 80% of its production lines and `./gradlew check` runs
- **THEN** `check` fails and reports the module's line coverage against the 80% threshold

#### Scenario: Branch coverage below threshold
- **WHEN** a module's tests cover less than 70% of its production branches and `./gradlew check` runs
- **THEN** `check` fails and reports the module's branch coverage against the 70% threshold

#### Scenario: Coverage at or above both thresholds
- **WHEN** a module has at least 80% line and 70% branch coverage
- **THEN** the coverage check passes

### Requirement: Coverage leaves out code that needs no test
The coverage thresholds SHALL exclude generated code and each deployable's application entry point. A module with no production code left to measure SHALL pass the coverage check.

#### Scenario: Skeleton modules pass coverage
- **WHEN** `./gradlew check` runs while the deployables contain only their application entry points and the `-api` modules contain no classes
- **THEN** the coverage check passes for every module

### Requirement: Migration files trace to a ticket
Every database migration file in a deployable SHALL be named `V{N}__{TICKET}_{description}.sql`, where `{N}` is the version number, `{TICKET}` is the GitHub issue number of the ticket that adds it, and `{description}` is lower-case snake_case. The build SHALL fail on any migration file that does not match.

#### Scenario: Misnamed migration fails the build
- **WHEN** a migration file whose name does not match the pattern, for example one with a non-numeric ticket, is added to either deployable and `./gradlew build` runs
- **THEN** the build fails and names the file

#### Scenario: Correctly named migrations pass
- **WHEN** every migration file in both deployables matches the pattern
- **THEN** the check passes

### Requirement: The build runs in parallel and reuses cached task outputs
`./gradlew build` SHALL run independent tasks in parallel and SHALL reuse task outputs, test results included, from the build cache when a task's inputs are unchanged. The evaluation suite SHALL never be restored from the cache, because it scores with the real model. On a pull request, CI SHALL read the cache that runs on `main` wrote, and SHALL NOT write to it.

#### Scenario: Unchanged tasks come from the cache
- **WHEN** `./gradlew build` runs after an earlier build of the same inputs filled the build cache, for example after `./gradlew clean`
- **THEN** the unchanged tasks, tests included, are restored and reported as `FROM-CACHE` instead of run again

#### Scenario: The evaluation suite always runs
- **WHEN** `./gradlew evaluationTest` runs after an earlier run of the same inputs
- **THEN** the suite runs again rather than being restored from the cache

#### Scenario: Pull requests read the cache from main
- **WHEN** a pull request's build check runs `./gradlew build` and `main`'s last build had the same inputs for a module
- **THEN** that module's tasks are restored from the cache, and the pull request's run adds nothing to the cache that other branches read

### Requirement: A cached build never passes a failing gate
With the build cache on, every gate in `check` SHALL pass or fail exactly as it does without the cache, including when the tests it reads were restored from the cache.

#### Scenario: Restored test results still fail the coverage gate
- **WHEN** a module whose tests pass but cover less than the threshold runs `check` with the build cache on, its build output is deleted, and `check` runs again
- **THEN** the second run restores the tests from the cache and still fails on the coverage gate

#### Scenario: Restored test results still pass the coverage gate
- **WHEN** a module whose tests meet the thresholds runs `check` with the build cache on, its build output is deleted, and `check` runs again
- **THEN** the second run restores the tests from the cache and passes the coverage gate

#### Scenario: Untested code fails again on a cached build
- **WHEN** a module whose code has no tests runs `check` twice with the build cache on
- **THEN** both runs fail on the coverage gate

#### Scenario: Empty test tiers still pass
- **WHEN** a module with empty test tiers runs `build` with the build cache on
- **THEN** the build passes, as it does without the cache
