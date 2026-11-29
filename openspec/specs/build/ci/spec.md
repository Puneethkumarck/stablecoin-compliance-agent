# build/ci Specification

## Purpose

Defines what continuous integration runs on every push and pull request, and which checks a pull request must pass before it can merge into `main`.

## Requirements

### Requirement: CI builds every push and pull request
CI SHALL run `./gradlew build` on every push to any branch and on every pull request, unless the change is documentation-only, and SHALL report failure when the build fails.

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
CI SHALL run `./gradlew evaluationTest` on every pull request, as its own check, unless the change is documentation-only. It SHALL NOT run, or report a check, for pushes. While the suite has no tests it SHALL need no secret.

#### Scenario: Pull request triggers evaluation
- **WHEN** a pull request is opened or updated
- **THEN** CI runs `./gradlew evaluationTest` as a check separate from the build, and it passes while the suite is empty

#### Scenario: Plain push skips evaluation
- **WHEN** a commit is pushed with no pull request
- **THEN** CI neither runs `evaluationTest` nor reports a skipped evaluation check on that commit

### Requirement: Build and evaluation are required to merge
A pull request into `main` SHALL NOT be mergeable, by anyone including repository administrators, until both the build check and the evaluation check have passed on its latest commit. A check skipped because the change is documentation-only counts as passed. The check names SHALL stay stable so the requirement keeps matching them.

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
CI SHALL run a Compose smoke check, as its own check with a stable name, on every push and every pull request, unless the change is documentation-only. It SHALL start the local system from empty volumes and pass only when every service defines a health check and reports healthy. It SHALL run outside `./gradlew build`.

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

### Requirement: Documentation-only changes skip the code checks
CI SHALL skip the build, the Compose smoke check and the evaluation suite when every file a push or pull request changes is documentation or agent tooling that no build step reads: the `docs/`, `openspec/`, `prototypes/`, `.claude/` and `.agents/` folders, Markdown files in the repository root, and `.gitignore`. Each skipped check SHALL still be reported, as skipped, so a documentation-only pull request is not left waiting on it. When CI cannot tell which files changed, it SHALL run every check.

#### Scenario: A documentation-only pull request skips the code checks
- **WHEN** a pull request changes only files under `docs/` and `openspec/`
- **THEN** the build, Compose smoke and evaluation checks are reported as skipped, and the pull request can merge

#### Scenario: Any code change runs every check
- **WHEN** a pull request changes a documentation file and any other file, such as a Gradle file, a workflow or Markdown under a source folder
- **THEN** CI runs the build, the Compose smoke check and the evaluation suite

#### Scenario: Unknown changes run every check
- **WHEN** CI has no base commit to compare with, such as the first push of a new branch, or the comparison fails
- **THEN** CI runs every check

### Requirement: The build check also checks the web app
The CI build check SHALL also install the web app from its lockfile and run its lint step, type check, tests and production build, on the same pushes and pull requests as `./gradlew build`, and SHALL fail when any of them fails. It SHALL use the pinned Node version.

#### Scenario: Web app lint error fails the build check
- **WHEN** a pull request adds a lint error to the web app
- **THEN** the build check fails, and the pull request cannot merge

#### Scenario: Web app build error fails the build check
- **WHEN** a pull request adds a type error or a failing test to the web app
- **THEN** the build check fails, and the pull request cannot merge

#### Scenario: Lockfile out of date fails the build check
- **WHEN** the web app's package manifest and lockfile disagree
- **THEN** the install step fails, and the build check fails

### Requirement: The smoke check verifies the web app
Beyond health, the Compose smoke check SHALL fail unless, in the running local system: the web app serves its landing page from the host, a health request through the web app's forwarding path reaches Answering and reports up, the web app's container cannot reach the ingester, and neither the web service's configuration nor the files it serves name the ingester.

#### Scenario: Web app does not serve its page
- **WHEN** the web app's landing page cannot be fetched from the host
- **THEN** the smoke check fails

#### Scenario: Forwarding to Answering broken
- **WHEN** a health request through the web app does not return Answering's health with status `UP`
- **THEN** the smoke check fails

#### Scenario: Web app can reach the ingester
- **WHEN** the web app's container can connect to the ingester
- **THEN** the smoke check fails

#### Scenario: Web app configuration names the ingester
- **WHEN** the web service's resolved Compose configuration, its web server configuration or its served files name the ingester
- **THEN** the smoke check fails
