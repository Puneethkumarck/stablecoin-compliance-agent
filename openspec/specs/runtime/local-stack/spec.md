# runtime/local-stack Specification

## Purpose

Defines the local system that one command starts: which services run, how their health gates the start order, which ports each one exposes, and the run instructions a fresh clone follows.

## Requirements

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

### Requirement: The ingester publishes no port
The ingester SHALL listen only on a management port, reachable from other services on the Compose network and not published to the host. Answering's API port SHALL be published to the host.

#### Scenario: Ingester health from the Compose network
- **WHEN** another service on the Compose network requests the ingester's health endpoint on its management port
- **THEN** it receives a healthy response

#### Scenario: Ingester unreachable from the host
- **WHEN** the local system is running
- **THEN** no ingester port is published on the host

#### Scenario: Answering reachable from the host
- **WHEN** the local system is running and a developer requests Answering's health endpoint from the host
- **THEN** it receives a healthy response

### Requirement: Kafka never creates topics on its own
The local Kafka broker SHALL run as a single KRaft node, without ZooKeeper, with its internal topics configured for one broker, and SHALL have broker auto-creation of topics switched off, so every topic exists only because the side that writes to it created it.

#### Scenario: Auto-creation is off
- **WHEN** the broker's configuration is inspected in the running local system
- **THEN** topic auto-creation is disabled

#### Scenario: Internal topics fit one broker
- **WHEN** the broker's configuration is inspected in the running local system
- **THEN** the consumer-offsets and transaction-state topics have a replication factor of 1

### Requirement: The embedding server sits behind a configured URL
The embedding server SHALL run a placeholder open-weights model, and both deployables SHALL be given its base URL through configuration rather than a hard-coded address. The model SHALL be changeable through configuration without changing the image.

#### Scenario: Deployables receive the URL
- **WHEN** the local system is running
- **THEN** each deployable's container is given the embedding server's base URL on the Compose network

### Requirement: A fresh clone runs by following the README
The repository's README SHALL list the prerequisites and give the commands to start the local system (`docker compose up`), build and test (`./gradlew build`), run the evaluation suite (`./gradlew evaluationTest`), and install, lint, test, build and run the web app on its own. It SHALL say that the build needs a running Docker daemon, and give the web app's address.

#### Scenario: Following the README on a fresh clone
- **WHEN** a developer with only the listed prerequisites clones the repository and runs the README's commands in order
- **THEN** the local system comes up healthy, `./gradlew build` succeeds, `./gradlew evaluationTest` succeeds, and the web app's own commands succeed

### Requirement: The web app is published to the host and reaches only Answering
The web app SHALL be published to the host on a loopback address. On the Compose network it SHALL be able to reach Answering and SHALL NOT be able to reach the ingester or any other service.

#### Scenario: Web app reachable from the host
- **WHEN** the local system is running and a developer requests the web app's landing page from the host
- **THEN** it receives the page

#### Scenario: Web app cannot reach the ingester
- **WHEN** the web app's container tries to connect to the ingester's management port
- **THEN** the connection fails because the ingester cannot be found from the web app's network
