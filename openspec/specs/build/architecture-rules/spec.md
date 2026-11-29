# build/architecture-rules Specification

## Purpose

The hexagonal layering that the ingester and Answering must follow, and how the build enforces it, so that code in the wrong layer fails `check` from the first class that breaks a rule.

## Requirements

### Requirement: Every class sits in a layer

Each deployable's root package SHALL contain a `domain`, an `application` and an `infrastructure` package. Every production class SHALL sit in one of them, except the deployable's main application class, which sits directly in the root package.

#### Scenario: Layer packages exist in both deployables
- **WHEN** the main source trees of the ingester and of Answering are listed
- **THEN** each deployable has `domain`, `application` and `infrastructure` packages under its root package

#### Scenario: Real code is all in layers
- **WHEN** `check` runs on either deployable
- **THEN** the layer-membership rule passes on its production classes

#### Scenario: A class outside the layers is reported
- **WHEN** the rule runs against a test-only class placed directly in the root package that is not the main application class
- **THEN** the rule reports that class as a violation

### Requirement: Dependencies point towards the domain

In each deployable, application code MAY depend on the domain, infrastructure code MAY depend on the domain, and domain code SHALL NOT depend on application or infrastructure code. Application and infrastructure code SHALL NOT depend on each other.

#### Scenario: Real code follows the dependency direction
- **WHEN** `check` runs on either deployable
- **THEN** the dependency-direction rule passes on its production classes

#### Scenario: Domain depending on infrastructure is reported
- **WHEN** the rule runs against a test-only domain class that uses an infrastructure class
- **THEN** the rule reports that class as a violation

#### Scenario: Domain depending on application is reported
- **WHEN** the rule runs against a test-only domain class that uses an application class
- **THEN** the rule reports that class as a violation

#### Scenario: Application depending on infrastructure is reported
- **WHEN** the rule runs against a test-only application class that uses an infrastructure class
- **THEN** the rule reports that class as a violation

#### Scenario: Infrastructure depending on application is reported
- **WHEN** the rule runs against a test-only infrastructure class that uses an application class
- **THEN** the rule reports that class as a violation

### Requirement: The domain uses only a narrow part of Spring

Domain code SHALL depend on Spring only through its stereotype, transaction and `data.domain` packages. It SHALL NOT depend on any other Spring package.

#### Scenario: Real domain code uses only the allowed Spring packages
- **WHEN** `check` runs on either deployable
- **THEN** the domain Spring rule passes on its production classes

#### Scenario: Other Spring imports in the domain are reported
- **WHEN** the rule runs against a test-only domain class that uses a Spring web class
- **THEN** the rule reports that class as a violation

#### Scenario: Allowed Spring imports are not reported
- **WHEN** the rule runs against a test-only domain class annotated as a Spring service and transactional, and using a Spring Data paging type
- **THEN** the rule reports no violation

### Requirement: The domain does not use JPA

Domain code SHALL NOT depend on JPA (`jakarta.persistence`). Persistence mapping belongs in infrastructure.

#### Scenario: Real domain code does not use JPA
- **WHEN** `check` runs on either deployable
- **THEN** the domain JPA rule passes on its production classes

#### Scenario: JPA in the domain is reported
- **WHEN** the rule runs against a test-only domain class annotated as a JPA entity
- **THEN** the rule reports that class as a violation

### Requirement: Adapters are package-private

An adapter, meaning an infrastructure class that implements an interface declared in the domain, directly or through a superclass, SHALL NOT be public. It is reached only through the domain interface it implements.

#### Scenario: Real adapters are package-private
- **WHEN** `check` runs on either deployable
- **THEN** the adapter-visibility rule passes on its production classes

#### Scenario: A public adapter is reported
- **WHEN** the rule runs against a test-only public infrastructure class that implements a domain interface
- **THEN** the rule reports that class as a violation

#### Scenario: A public adapter that implements its port through a superclass is reported
- **WHEN** the rule runs against a test-only public infrastructure class whose superclass implements a domain interface
- **THEN** the rule reports that class as a violation

### Requirement: The ingester has no REST controllers

The ingester SHALL contain no annotated web controller or controller advice, because it serves no API (ADR 0019). A REST controller in the ingester SHALL fail the build.

#### Scenario: The ingester's real code has no controller
- **WHEN** `check` runs on the ingester
- **THEN** the no-controller rule passes on its production classes

#### Scenario: A REST controller in the ingester fails the build
- **WHEN** the rule runs against a test-only class annotated as a REST controller
- **THEN** the rule reports that class as a violation, and the same violation in production code would fail the ingester's `check`

### Requirement: Every rule proves it still fires

Each architecture rule SHALL have a committed negative test that runs it against a test-only class that breaks it and checks that the violation is reported. Test-only classes SHALL NOT be part of the production classes the rules check.

#### Scenario: A rule that stops matching is caught
- **WHEN** a rule is changed so that it no longer reports its test-only violating class
- **THEN** that rule's negative test fails

### Requirement: Rules may match no classes yet

A rule whose subject has no classes yet (for example, no adapters exist) SHALL pass, and this SHALL be allowed explicitly for each such rule, not by a project-wide setting. The existing root-package rule stays strict.

#### Scenario: An empty rule passes
- **WHEN** `check` runs on a deployable whose infrastructure has no adapters yet
- **THEN** the adapter-visibility rule passes instead of failing for matching no classes

#### Scenario: The root-package rule still fails on no classes
- **WHEN** the root-package rule runs against an empty set of classes
- **THEN** it fails for matching no classes

### Requirement: The application layer does not use persistence APIs
Application-layer code, which includes REST controllers, Kafka listeners and configuration, SHALL NOT depend on JPA (`jakarta.persistence`), JDBC (`java.sql`, `org.springframework.jdbc`) or Spring Data repositories (`org.springframework.data.repository`, `org.springframework.data.jpa`). It reaches persistence only through domain handlers and ports.

#### Scenario: Real application code does not use persistence APIs
- **WHEN** `check` runs on either deployable
- **THEN** the application-persistence rule passes on its production classes

#### Scenario: A listener that writes through JDBC is reported
- **WHEN** the rule runs against a test-only application-layer class that uses a JDBC template
- **THEN** the rule reports that class as a violation

#### Scenario: An application class that uses an entity manager is reported
- **WHEN** the rule runs against a test-only application-layer class that uses a JPA entity manager
- **THEN** the rule reports that class as a violation
