# build/module-structure Specification

## Purpose

Defines the backend's two deployables and their four modules, which modules are runnable and under which root packages, and the dependency rules between modules that keep the ingester and Answering separate (ADR 0019).

## Requirements

### Requirement: One build holds two deployables of two modules each
The backend SHALL be one Gradle build. Each deployable SHALL be its own folder, `ingester` and `answering`, holding an app module and an `-api` contract module: `ingester-app`, `ingester-api`, `answering-app` and `answering-api`. A single build command SHALL compile and verify all of them.

#### Scenario: Building the whole backend
- **WHEN** a developer runs `./gradlew build` on a clean checkout
- **THEN** all four modules are compiled and verified, and the build succeeds

#### Scenario: Module folder missing
- **WHEN** a module's folder has been moved or renamed so the build no longer finds it
- **THEN** the build fails before running any task and names the missing module, rather than building an empty module

### Requirement: The -api modules keep distinct names
Each `-api` module SHALL carry its deployable's name (`ingester-api`, `answering-api`), so no two modules share a name.

#### Scenario: Answering depends on both contracts
- **WHEN** Answering's app module depends on both `-api` modules
- **THEN** both resolve as separate modules and the build succeeds

### Requirement: Both deployables start
The ingester's and Answering's app modules SHALL each be a runnable application that starts successfully, with an application context that loads in a test.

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
The build SHALL fail when any module of the ingester declares a dependency, in any configuration, on any module of Answering.

#### Scenario: Ingester app depends on answering-api
- **WHEN** a dependency from `ingester-app` on `answering-api` is added
- **THEN** the build fails and the error names the forbidden dependency

#### Scenario: Ingester app depends on answering-app
- **WHEN** a dependency from `ingester-app` on `answering-app` is added
- **THEN** the build fails and the error names the forbidden dependency

#### Scenario: Ingester contract depends on answering-app
- **WHEN** a dependency from `ingester-api` on `answering-app` is added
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
`answering-app` SHALL be allowed to depend on `ingester-api` and `answering-api`, and `ingester-app` on `ingester-api`. The module rules SHALL NOT fail the build for these. `answering-app` → `ingester-api` is the only dependency that crosses the two deployable folders.

#### Scenario: Current module graph passes
- **WHEN** the build runs with `answering-app` depending on both `-api` modules and `ingester-app` depending on `ingester-api`
- **THEN** the module rules report no violation
