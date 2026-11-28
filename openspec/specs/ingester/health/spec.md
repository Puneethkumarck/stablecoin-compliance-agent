# ingester/health Specification

## Purpose

Defines what the ingester needs to start and report healthy: its own database, migrated at startup, connection settings from configuration, health on a management port only, and the startup safeguard against Spring Cloud Stream.

## Requirements

### Requirement: The ingester takes its connections from configuration
The ingester SHALL take its database URL, username and password, the Kafka bootstrap servers and the embedding server's base URL from configuration that the environment can override. Defaults SHALL point at the local system started from the host.

#### Scenario: Compose overrides the defaults
- **WHEN** the ingester runs inside the local system
- **THEN** it holds connections to the ingester's database, as the ingester's role, at the address Compose gives it rather than the host default

### Requirement: The ingester migrates its own database at startup
The ingester SHALL apply its pending migrations to its own database when it starts, before it reports healthy. If its migrations fail, it SHALL NOT report healthy.

#### Scenario: Fresh database is migrated
- **WHEN** the ingester starts against an empty database
- **THEN** all of its migrations are applied and recorded as successful before it reports healthy

#### Scenario: Already-migrated database is left alone
- **WHEN** the ingester starts against a database where all of its migrations are already applied
- **THEN** no migration runs again, and it reports healthy

### Requirement: The ingester reports health on a management port only
The ingester SHALL serve no application HTTP port. Its health endpoint SHALL be served only on a separate management port, and SHALL report up only when the ingester's database is reachable.

#### Scenario: Health on the management port
- **WHEN** the ingester is running with its database reachable and its health endpoint is requested on the management port
- **THEN** the response reports up

#### Scenario: No application port
- **WHEN** the ingester is running
- **THEN** it accepts no connections on an application port, only on the management port

### Requirement: Spring Cloud Stream cannot break the ingester's startup
The ingester SHALL exclude the Spring Cloud Stream auto-configurations in its main configuration, in every profile, so they cannot start even if Spring Cloud Stream reaches the classpath transitively (system design §3.1). The exclusion SHALL be harmless while Spring Cloud Stream is absent.

#### Scenario: Exclusion is in effect
- **WHEN** the ingester's application context starts
- **THEN** its effective auto-configuration exclusions contain the Spring Cloud Stream auto-configurations

#### Scenario: Exclusion is harmless without Spring Cloud Stream
- **WHEN** the ingester starts with no Spring Cloud Stream class on its classpath
- **THEN** it starts normally
