# ingester/event-publishing Specification

## Purpose

How the ingester's events reach Kafka: only together with the transaction that produced them, one record per publish, with the key, headers and JSON payload that Answering relies on, through outbox tables owned by the ingester's migrations.

## Requirements

### Requirement: An event reaches Kafka only if its transaction commits
An event published by the ingester's domain SHALL be stored in the same database transaction as the caller's state change. It SHALL be sent to Kafka only after that transaction commits. If the transaction rolls back, no record of it SHALL be kept and nothing SHALL be sent.

#### Scenario: Committed publish is delivered once
- **WHEN** a `source.fetch-failed` event is published inside a transaction that commits
- **THEN** exactly one record for it arrives on the `source.fetch-failed` topic

#### Scenario: Rolled-back publish leaves nothing behind
- **WHEN** a `source.fetch-failed` event is published inside a transaction that then rolls back
- **THEN** no outbox row for it exists after the rollback
- **AND** no record arrives on the `source.fetch-failed` topic within a bounded wait

### Requirement: Publishing requires an existing transaction
Publishing an event outside a transaction SHALL fail immediately, and SHALL store and send nothing.

#### Scenario: Publish without a transaction fails
- **WHEN** a `source.fetch-failed` event is published with no transaction active
- **THEN** the publish fails with an error
- **AND** no outbox row is written and nothing arrives on the topic

### Requirement: Every record carries its key, event id and type
Each source event record SHALL be keyed by its Official source. It SHALL carry a fresh, unique UUID in `X-Event-Id`, as the UUID's standard text form in UTF-8, and the event's type in the JSON type header, and no other headers. Its value SHALL be the event as JSON.

#### Scenario: Source event record shape
- **WHEN** a `source.fetch-failed` event for an Official source is published and its transaction commits
- **THEN** the record on the topic has the Official source as its key
- **AND** an `X-Event-Id` header holding a UUID
- **AND** a type header naming the `source.fetch-failed` event type from the ingester's contract
- **AND** no headers other than those two
- **AND** a JSON value that reads back as an event equal to the one published

#### Scenario: Each publish gets its own event id
- **WHEN** the same event is published twice, in two committed transactions
- **THEN** the two records carry different `X-Event-Id` values

### Requirement: The wire format is captured as a fixture for consumers
The key, every header and the value bytes of a real `source.fetch-failed` record SHALL be kept as a fixture in the ingester's contract test fixtures, which consumers can use without depending on the ingester. The fixture's bytes SHALL be stored so that no line-ending conversion alters them. A test SHALL fail when the live record stops matching the fixture.

#### Scenario: Fixture matches the live record
- **WHEN** the fixture's event is published and its record is read from the topic
- **THEN** the record's header names equal the fixture's
- **AND** its key, type header and value bytes equal the fixture's
- **AND** its `X-Event-Id` is a UUID, as the fixture's is
- **AND** any difference fails the test until the fixture is deliberately updated

### Requirement: The ingester creates the topics it writes
The ingester SHALL create each topic it publishes to when it starts, so it never depends on broker auto-creation. `source.fetch-failed` SHALL have three partitions, a placeholder until real volumes are known.

#### Scenario: Topic exists after startup
- **WHEN** the ingester starts against a broker with topic auto-creation off
- **THEN** the `source.fetch-failed` topic exists with three partitions

### Requirement: Outbox tables are owned by the ingester's migrations
The outbox tables SHALL be created by the ingester's schema migrations, with the `ingester_` prefix. The outbox SHALL NOT create or alter tables itself in any profile, and SHALL NOT touch the database before the migrations have run.

#### Scenario: Start against an empty database
- **WHEN** the ingester starts against a newly created, empty database
- **THEN** it starts and reports healthy
- **AND** the outbox tables exist with the `ingester_` prefix, created by a recorded migration
- **AND** no outbox database error is logged during startup or the first polling cycles

### Requirement: Completed records are deleted unless configured otherwise
Once a record has been sent, its outbox row SHALL be deleted by default. A setting SHALL keep completed rows so that tests can inspect them.

#### Scenario: Completed row is deleted by default
- **WHEN** a published record has been sent and the default setting applies
- **THEN** its outbox row no longer exists

#### Scenario: Completed row is kept when configured
- **WHEN** a published record has been sent and completed rows are configured to be kept
- **THEN** its outbox row still exists and is marked completed
