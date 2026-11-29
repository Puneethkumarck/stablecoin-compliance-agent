# Spec Delta

## ADDED Requirements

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
