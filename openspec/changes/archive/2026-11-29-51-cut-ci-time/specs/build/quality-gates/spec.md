# Spec Delta

## ADDED Requirements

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
