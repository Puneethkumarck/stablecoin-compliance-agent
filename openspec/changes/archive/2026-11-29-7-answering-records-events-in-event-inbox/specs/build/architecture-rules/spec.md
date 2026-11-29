# Spec Delta

## ADDED Requirements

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
