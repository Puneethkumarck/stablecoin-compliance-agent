# build/ci Specification

## Purpose

Defines what continuous integration runs on every push and pull request, and which checks a pull request must pass before it can merge into `main`.

## Requirements

### Requirement: CI builds every push and pull request
CI SHALL run `./gradlew build` on every push to any branch and on every pull request, and SHALL report failure when the build fails.

#### Scenario: Push triggers the build
- **WHEN** a commit is pushed to any branch
- **THEN** CI runs `./gradlew build` on it and reports the result on the commit

#### Scenario: Pull request triggers the build
- **WHEN** a pull request is opened or updated
- **THEN** CI runs `./gradlew build` on it and reports the result on the pull request

#### Scenario: A failing build fails CI
- **WHEN** `./gradlew build` fails in CI, for example because of a formatting violation, a coverage shortfall or a forbidden module dependency
- **THEN** the CI check is reported as failed

### Requirement: CI runs the evaluation suite on pull requests
CI SHALL run `./gradlew evaluationTest` on every pull request, as its own check. It SHALL NOT run, or report a check, for pushes. While the suite has no tests it SHALL need no secret.

#### Scenario: Pull request triggers evaluation
- **WHEN** a pull request is opened or updated
- **THEN** CI runs `./gradlew evaluationTest` as a check separate from the build, and it passes while the suite is empty

#### Scenario: Plain push skips evaluation
- **WHEN** a commit is pushed with no pull request
- **THEN** CI neither runs `evaluationTest` nor reports a skipped evaluation check on that commit

### Requirement: Build and evaluation are required to merge
A pull request into `main` SHALL NOT be mergeable, by anyone including repository administrators, until both the build check and the evaluation check have passed on its latest commit. The check names SHALL stay stable so the requirement keeps matching them.

#### Scenario: Failing evaluation blocks merge
- **WHEN** a pull request's evaluation check fails or has not run
- **THEN** GitHub does not allow it to merge into `main`

#### Scenario: Failing build blocks merge
- **WHEN** a pull request's build check fails or has not run
- **THEN** GitHub does not allow it to merge into `main`

#### Scenario: Both checks pass
- **WHEN** both checks pass on a pull request's latest commit
- **THEN** the checks no longer block the merge
