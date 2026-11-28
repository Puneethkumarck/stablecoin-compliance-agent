# answering/health Specification

## Purpose

Defines what Answering needs to start and report healthy: its own database, migrated at startup, connection settings from configuration, health on its API port, and the startup safeguard against Spring Cloud Stream.

## Requirements

### Requirement: Answering takes its connections from configuration
Answering SHALL take its database URL, username and password, the Kafka bootstrap servers and the embedding server's base URL from configuration that the environment can override. Defaults SHALL point at the local system started from the host.

#### Scenario: Compose overrides the defaults
- **WHEN** Answering runs inside the local system
- **THEN** it holds connections to Answering's database, as Answering's role, at the address Compose gives it rather than the host default

### Requirement: Answering migrates its own database at startup
Answering SHALL apply its pending migrations to its own database when it starts, before it reports healthy. If its migrations fail, it SHALL NOT report healthy.

#### Scenario: Fresh database is migrated
- **WHEN** Answering starts against an empty database
- **THEN** all of its migrations are applied and recorded as successful before it reports healthy

#### Scenario: Already-migrated database is left alone
- **WHEN** Answering starts against a database where all of its migrations are already applied
- **THEN** no migration runs again, and it reports healthy

### Requirement: Answering reports health on its API port
Answering SHALL expose its health endpoint on the same port as its API, and that endpoint SHALL report up only when Answering's database is reachable.

#### Scenario: Health on the API port
- **WHEN** Answering is running with its database reachable and its health endpoint is requested on its API port
- **THEN** the response reports up

### Requirement: Spring Cloud Stream cannot break Answering's startup
Answering SHALL exclude the Spring Cloud Stream auto-configurations in its main configuration, in every profile, so they cannot start even if Spring Cloud Stream reaches the classpath transitively (system design §3.1). The exclusion SHALL be harmless while Spring Cloud Stream is absent.

#### Scenario: Exclusion is in effect
- **WHEN** Answering's application context starts
- **THEN** its effective auto-configuration exclusions contain the Spring Cloud Stream auto-configurations

#### Scenario: Exclusion is harmless without Spring Cloud Stream
- **WHEN** Answering starts with no Spring Cloud Stream class on its classpath
- **THEN** it starts normally
