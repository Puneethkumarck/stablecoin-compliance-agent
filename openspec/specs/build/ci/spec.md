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

### Requirement: CI runs the Compose smoke check on every push and pull request
CI SHALL run a Compose smoke check, as its own check with a stable name, on every push and every pull request. It SHALL start the local system from empty volumes and pass only when every service defines a health check and reports healthy. It SHALL run outside `./gradlew build`.

#### Scenario: Healthy system passes
- **WHEN** the smoke check starts the local system from empty volumes and every service reports healthy
- **THEN** the smoke check passes

#### Scenario: Unhealthy service fails
- **WHEN** any service fails to report healthy within the smoke check's time limit
- **THEN** the smoke check fails, and its output includes that service's logs

#### Scenario: Service without a health check fails
- **WHEN** a service in the local system defines no health check
- **THEN** the smoke check fails and names the service

#### Scenario: Build stays free of Compose
- **WHEN** `./gradlew build` runs
- **THEN** it builds no container image and starts no Compose service

### Requirement: The smoke check verifies isolation and configuration
Beyond health, the Compose smoke check SHALL fail unless, in the running local system: each deployable role is refused by the other deployable's database and accepted by its own, each deployable is connected to its own database as its own role, Answering's database has the `vector` extension, Kafka has topic auto-creation off and one-broker internal topics, and the ingester publishes no host port and refuses an application port.

#### Scenario: Cross-database connection allowed
- **WHEN** either deployable's role can connect to the other deployable's database
- **THEN** the smoke check fails

#### Scenario: Deployable connected as the wrong role
- **WHEN** a deployable's database connections belong to a role other than its own
- **THEN** the smoke check fails

#### Scenario: Vector extension missing
- **WHEN** Answering's database has no `vector` extension after Answering is healthy
- **THEN** the smoke check fails

#### Scenario: Ingester port published
- **WHEN** the ingester publishes any port on the host, or accepts a connection on an application port
- **THEN** the smoke check fails

#### Scenario: Kafka misconfigured
- **WHEN** the Kafka broker has topic auto-creation enabled, or an internal-topic replication factor other than 1
- **THEN** the smoke check fails

### Requirement: The smoke check verifies a restart
The Compose smoke check SHALL restart the local system without removing volumes, and SHALL fail unless every service becomes healthy again with each deployable's schema history unchanged.

#### Scenario: Restart re-runs a migration
- **WHEN** the local system is restarted without removing volumes and a deployable's schema history gains a row
- **THEN** the smoke check fails

#### Scenario: Restart keeps everything healthy
- **WHEN** the local system is restarted without removing volumes and every service becomes healthy with unchanged schema histories
- **THEN** the restart check passes
