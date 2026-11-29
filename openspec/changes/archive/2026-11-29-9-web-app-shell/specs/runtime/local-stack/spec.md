# Spec Delta

## MODIFIED Requirements

### Requirement: One command starts the whole local system
`docker compose up`, run from the repository root of a fresh clone on empty volumes, SHALL start PostgreSQL with pgvector, Kafka, the embedding server, the ingester, Answering and the web app, and SHALL bring every one of them to healthy without manual steps.

#### Scenario: Empty volumes come up healthy
- **WHEN** `docker compose up` runs on a machine with no volumes or images from this project
- **THEN** every service, including the web app, reaches the healthy state

#### Scenario: Restart keeps the data
- **WHEN** the system is stopped without removing volumes and started again
- **THEN** every service reaches healthy again, the databases keep their migrated schemas, and no migration runs a second time

### Requirement: Every service has a health check
Every service in the local system SHALL define a health check that reports healthy only when the service can do its job: the database accepts connections over the network once its first-start setup has finished, the Kafka broker answers, the embedding server has loaded its model, each deployable's health endpoint reports up, and the web app serves its landing page.

#### Scenario: Embedding server is not healthy while its model loads
- **WHEN** the embedding server is still downloading or loading its model
- **THEN** it does not report healthy

#### Scenario: Database is not healthy during first-start setup
- **WHEN** PostgreSQL is still creating the deployable databases and roles on an empty volume
- **THEN** it does not report healthy

#### Scenario: Web app is healthy once it serves its page
- **WHEN** the web app's server is up and serves the landing page
- **THEN** the web app reports healthy

### Requirement: Health checks gate the start order
Each deployable SHALL start only after PostgreSQL, Kafka and the embedding server report healthy. The web app SHALL start only after Answering reports healthy.

#### Scenario: Deployables wait for their dependencies
- **WHEN** the local system starts
- **THEN** neither deployable starts before PostgreSQL, Kafka and the embedding server are healthy

#### Scenario: Web app waits for Answering
- **WHEN** the local system starts
- **THEN** the web app does not start before Answering is healthy

### Requirement: A fresh clone runs by following the README
The repository's README SHALL list the prerequisites and give the commands to start the local system (`docker compose up`), build and test (`./gradlew build`), run the evaluation suite (`./gradlew evaluationTest`), and install, lint, test, build and run the web app on its own. It SHALL say that the build needs a running Docker daemon, and give the web app's address.

#### Scenario: Following the README on a fresh clone
- **WHEN** a developer with only the listed prerequisites clones the repository and runs the README's commands in order
- **THEN** the local system comes up healthy, `./gradlew build` succeeds, `./gradlew evaluationTest` succeeds, and the web app's own commands succeed

## ADDED Requirements

### Requirement: The web app is published to the host and reaches only Answering
The web app SHALL be published to the host on a loopback address. On the Compose network it SHALL be able to reach Answering and SHALL NOT be able to reach the ingester or any other service.

#### Scenario: Web app reachable from the host
- **WHEN** the local system is running and a developer requests the web app's landing page from the host
- **THEN** it receives the page

#### Scenario: Web app cannot reach the ingester
- **WHEN** the web app's container tries to connect to the ingester's management port
- **THEN** the connection fails because the ingester cannot be found from the web app's network
