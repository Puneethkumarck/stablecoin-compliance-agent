# Spec Delta

## Purpose

Defines the backend's four modules, which of them are runnable deployables and under which root packages, and the dependency rules between modules that keep the ingester and Answering separate (ADR 0019).

## ADDED Requirements

### Requirement: One build holds the four modules
The backend SHALL be one Gradle build with exactly four modules: `ingester`, `ingester-api`, `answering` and `answering-api`. A single build command SHALL compile and verify all of them.

#### Scenario: Building the whole backend
- **WHEN** a developer runs `./gradlew build` on a clean checkout
- **THEN** all four modules are compiled and verified, and the build succeeds

### Requirement: Both deployables start
`ingester` and `answering` SHALL each be a runnable application that starts successfully, with an application context that loads in a test.

#### Scenario: Ingester starts
- **WHEN** the ingester application is started in a test
- **THEN** its application context loads without error

#### Scenario: Answering starts
- **WHEN** the Answering application is started in a test
- **THEN** its application context loads without error

### Requirement: Deployables use their own root packages
The ingester's code SHALL live under the root package `dev.stablecoin.agent.ingester` and Answering's under `dev.stablecoin.agent.answering`. Each application's entry point SHALL sit in its root package.

#### Scenario: Ingester root package
- **WHEN** the ingester's compiled classes are inspected
- **THEN** its application entry point is in `dev.stablecoin.agent.ingester` and no class lies outside that package

#### Scenario: Answering root package
- **WHEN** Answering's compiled classes are inspected
- **THEN** its application entry point is in `dev.stablecoin.agent.answering` and no class lies outside that package

### Requirement: The ingester never depends on Answering
The build SHALL fail when `ingester` declares a dependency, in any configuration, on `answering` or `answering-api`.

#### Scenario: Forbidden dependency on answering-api
- **WHEN** a dependency from `ingester` on `answering-api` is added
- **THEN** the build fails and the error names the forbidden dependency

#### Scenario: Forbidden dependency on answering
- **WHEN** a dependency from `ingester` on `answering` is added
- **THEN** the build fails and the error names the forbidden dependency

### Requirement: API modules stay free of Spring Boot
The build SHALL fail when `ingester-api` or `answering-api` has any Spring Boot module on its compile or runtime classpath, declared directly or arriving transitively.

#### Scenario: Spring Boot dependency in an API module
- **WHEN** a Spring Boot dependency is added to `ingester-api` or `answering-api`
- **THEN** the build fails and the error names the module and the Spring Boot dependency

### Requirement: API modules do not depend on each other
The build SHALL fail when `ingester-api` depends on `answering-api`, or `answering-api` depends on `ingester-api`.

#### Scenario: Dependency between the API modules
- **WHEN** a dependency between `ingester-api` and `answering-api` is added, in either direction
- **THEN** the build fails and the error names the forbidden dependency

### Requirement: Permitted module dependencies
`answering` SHALL be allowed to depend on `ingester-api` and `answering-api`, and `ingester` on `ingester-api`. The module rules SHALL NOT fail the build for these.

#### Scenario: Current module graph passes
- **WHEN** the build runs with `answering` depending on both `-api` modules and `ingester` depending on `ingester-api`
- **THEN** the module rules report no violation
