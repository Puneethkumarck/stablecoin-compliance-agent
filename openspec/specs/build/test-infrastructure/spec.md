# build/test-infrastructure Specification

## Purpose

Gives each deployable's integration and business tests one shared way to start real PostgreSQL with pgvector and Kafka, matching the local runtime, plus the argument matchers the testing standards require.

## Requirements

### Requirement: Integration tests run against real infrastructure
Each deployable's integration and business tiers SHALL be able to start the full application against a real PostgreSQL with pgvector and a real Kafka broker, both started by the test setup. Tests SHALL get the connection details from the started containers, never from fixed addresses or JVM-wide system properties.

#### Scenario: Integration test sees the migrated schema
- **WHEN** an integration test in either deployable starts on the shared setup
- **THEN** it runs against a database with that deployable's migrations applied

#### Scenario: Application context tests use the shared setup
- **WHEN** a deployable's application-context test runs
- **THEN** it starts on the shared setup and succeeds

### Requirement: Test infrastructure matches the local runtime
The test setup SHALL use the same PostgreSQL with pgvector image as the local runtime, so its PostgreSQL major and pgvector version match PRD §9, and the same Kafka image as the local runtime. An image mismatch SHALL fail the build. The test Kafka broker SHALL have topic auto-creation switched off, as the local broker does.

#### Scenario: Images drift apart
- **WHEN** the PostgreSQL or Kafka image in the local runtime differs from the one the test setup uses
- **THEN** `./gradlew build` fails and names both images, even when the local runtime definition is the only file changed since the last build

#### Scenario: Test broker does not create topics
- **WHEN** the test Kafka broker's configuration is inspected
- **THEN** topic auto-creation is disabled

### Requirement: Argument matchers ignore timestamps and named fields
Each deployable's test fixtures SHALL provide `eqIgnoringTimestamps()` and `eqIgnoring()` argument matchers. They SHALL match an argument that is recursively equal to the expected object, ignoring every date or time field, and, for `eqIgnoring()`, the named fields too.

#### Scenario: Only timestamps differ
- **WHEN** a mock is stubbed or verified with `eqIgnoringTimestamps(expected)` and receives an object that differs from `expected` only in date or time fields
- **THEN** the argument matches

#### Scenario: A named field differs
- **WHEN** a mock is stubbed or verified with `eqIgnoring(expected, "eventId")` and receives an object that differs only in `eventId` and timestamps
- **THEN** the argument matches

#### Scenario: Another field differs
- **WHEN** a mock is stubbed or verified with either matcher and receives an object that differs in a field that is neither a timestamp nor named
- **THEN** the argument does not match

### Requirement: Tests can cut Kafka off without changing its address
The ingester's test fixtures SHALL provide a Kafka broker that a test can make unreachable and then reachable again, while clients keep using the same address. Cutting it off SHALL drop open connections and refuse new ones. It SHALL be separate from the broker the other tests share, so an outage test never disturbs them.

#### Scenario: Broker is cut off and restored
- **GIVEN** a client connected to the cut-off-capable broker
- **WHEN** the test cuts the broker off
- **THEN** the client's requests to that address fail
- **AND** when the test restores it, the same client at the same address succeeds again

#### Scenario: Shared broker is unaffected
- **WHEN** an outage test cuts its broker off
- **THEN** the broker shared by the other integration tests stays reachable
