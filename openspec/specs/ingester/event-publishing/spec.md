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

### Requirement: A record is retried until Kafka accepts it
When Kafka cannot be reached, the ingester SHALL keep each committed record and retry it with exponential backoff, with no limit on the number of attempts. Once Kafka is reachable again, the record SHALL arrive on its topic. A send reported as failed SHALL have been abandoned by the producer, so the producer adds no copy of its own. Delivery overall is at least once, and consumers skip duplicates by `X-Event-Id`.

#### Scenario: Record outlives an outage longer than five failures
- **GIVEN** Kafka is unreachable at the address the ingester uses, and that address does not change
- **WHEN** a `source.fetch-failed` event is published and its transaction commits
- **AND** the record's failure count passes 5
- **AND** Kafka becomes reachable again at the same address
- **THEN** exactly one record for that event arrives on the `source.fetch-failed` topic
- **AND** no second copy of it arrives within a bounded wait afterwards

### Requirement: A failing record holds back later records with the same key
While a record has not been sent, no later record with the same key SHALL be sent. Records with the same key SHALL arrive in the order they were published.

#### Scenario: Second record waits behind the failing first
- **GIVEN** Kafka is unreachable
- **WHEN** two events with the same Official source are published in two committed transactions, one after the other
- **THEN** while Kafka stays unreachable, the first record's failure count rises and the second record is never attempted
- **AND** once Kafka is reachable again, both records arrive on the topic once each, the first before the second

### Requirement: A record failing for too long raises an alert
When a record has been failing for longer than a configured time, measured from when it was published, each further failed attempt, whatever made it fail, SHALL log at error level and increment a counter metric. The log SHALL name the record, its key, its topic and its failure count. Before that time a failed attempt SHALL raise neither.

#### Scenario: Record fails past the configured time
- **GIVEN** Kafka is unreachable
- **AND** the stuck-record time is configured shorter than the outage
- **WHEN** a `source.fetch-failed` event is published and keeps failing past that time
- **THEN** the stuck-record counter for the `source.fetch-failed` topic is above zero
- **AND** an error-level log names the record's id, its key, the topic and its failure count

#### Scenario: Record that recovers in time raises nothing
- **GIVEN** the stuck-record time is longer than the outage
- **WHEN** a record fails and is then delivered
- **THEN** the stuck-record counter is unchanged and no stuck-record error is logged

### Requirement: Production configuration never gives up on a record
The ingester's production configuration SHALL set no retry limit that a record can reach. It SHALL use exponential backoff capped at 60 s, hold later records with the same key behind a failing one, and wait 10 s for each send. The producer's delivery timeout SHALL be shorter than the send wait. A test profile SHALL NOT change the retry limit or the ordering.

#### Scenario: Production settings
- **WHEN** the ingester's configuration is read without any test profile
- **THEN** the retry limit is 2147483647, which a failure count can never exceed
- **AND** the retry policy is exponential with a 60 s maximum delay
- **AND** processing stops at the first failing record of each key
- **AND** the send wait is 10 s, and the stuck-record time is 5 minutes
- **AND** the producer's delivery timeout is shorter than the send wait

#### Scenario: Test profile keeps the limit and the ordering
- **WHEN** the ingester's configuration is read with the test profile
- **THEN** the retry limit and the stop-at-first-failure setting equal the production values
- **AND** the backoff's initial and maximum delays are under one second
