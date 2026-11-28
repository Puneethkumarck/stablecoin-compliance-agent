# build/test-tiers Specification

## Purpose

Defines the separate test tiers each deployable has, the task that runs each one, and which tiers the everyday build includes, so the real model is used only by the evaluation suite.

## Requirements

### Requirement: Each deployable has the standard test tiers
Each deployable SHALL have separate unit, integration and business test tiers, each in its own source set, and a shared test-fixtures set. Each test tier SHALL have its own task: `test`, `integrationTest` and `businessTest`. Every test tier SHALL be able to use the test fixtures.

#### Scenario: Each tier runs on its own
- **WHEN** a developer runs `./gradlew integrationTest`
- **THEN** only integration tests run, and unit and business tests do not

#### Scenario: Fixtures are shared
- **WHEN** a test in any tier refers to a fixture in the deployable's test-fixtures set
- **THEN** it compiles and runs

### Requirement: The build runs every tier except evaluation
`./gradlew build` and `./gradlew check` SHALL run the unit, integration and business tiers of every deployable, and the unit tier of each `-api` module. Within a deployable, integration tests SHALL run after unit tests, and business tests after integration tests.

#### Scenario: Build includes the three tiers
- **WHEN** `./gradlew build` runs
- **THEN** the `test`, `integrationTest` and `businessTest` tasks of each deployable run as part of it

### Requirement: The evaluation suite is a separate task
Answering SHALL have an evaluation suite, in its own source set, run only by `./gradlew evaluationTest`. `test`, `check` and `build` SHALL never run it.

#### Scenario: Build leaves evaluation out
- **WHEN** `./gradlew build` runs
- **THEN** the `evaluationTest` task does not run

#### Scenario: Evaluation runs on request
- **WHEN** a developer runs `./gradlew evaluationTest`
- **THEN** the evaluation suite runs, and the unit, integration and business tiers do not

### Requirement: An empty evaluation suite passes without a key
While the evaluation suite has no tests, `./gradlew evaluationTest` SHALL succeed, SHALL be configured explicitly to pass when it finds no tests, and SHALL need no model API key or other secret.

#### Scenario: Empty suite with no API key
- **WHEN** `./gradlew evaluationTest` runs with no tests in the suite and no model API key in the environment
- **THEN** the task succeeds

#### Scenario: Suite with sources but no discovered tests
- **WHEN** the evaluation suite contains compiled sources but no test is discovered
- **THEN** `./gradlew evaluationTest` still succeeds

### Requirement: Empty tiers do not fail the build
A test tier with no tests SHALL NOT fail `./gradlew build`.

#### Scenario: Skeleton with empty tiers
- **WHEN** `./gradlew build` runs while a deployable's integration and business tiers contain no tests
- **THEN** the build succeeds
