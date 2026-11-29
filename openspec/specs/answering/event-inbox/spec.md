# answering/event-inbox Specification

## Purpose

How Answering records every event the ingester publishes exactly once in its `event_inbox`, with the fields that let a database-driven loader later process each Instrument's events in published order (system design §3.1).

## Requirements

### Requirement: Each consumed event is recorded as one inbox row
When Answering consumes an ingester event, it SHALL record and commit one `event_inbox` row. The row SHALL hold the `X-Event-Id` value as the event id, the topic, the record key, the event type, the Kafka partition and offset, the event payload as JSON, and the time Answering received it.

#### Scenario: The wire-format record is recorded with every field
- **WHEN** the committed `source.fetch-failed` wire-format record is produced to its topic byte for byte, with its key, its headers and its value bytes unchanged
- **THEN** exactly one `event_inbox` row appears for its `X-Event-Id`, holding that topic and key, event type `SourceFetchFailed`, the partition and offset Kafka assigned when the record was produced, a payload equal as JSON to the fixture's value, and a received-at time

### Requirement: A redelivered event is skipped
An event whose event id already has an `event_inbox` row SHALL NOT create a second row or change the existing one. Answering SHALL still treat the delivery as handled, so the consumer moves on to the next record.

#### Scenario: The same event id delivered twice
- **WHEN** the same record, with the same `X-Event-Id`, is delivered twice, and a later record with the same key and a different event id follows it
- **THEN** once the later record's row has appeared, there is exactly one row for the repeated event id

### Requirement: Inbox rows carry no tenant or Generation
`event_inbox` holds operational data, not Library or tenant data. It SHALL have no `tenant_id` and no `generation_id` column (ADR 0010).

#### Scenario: Migrated inbox columns
- **WHEN** Answering's migrations have run
- **THEN** `event_inbox` has exactly the event id, topic, record key, event type, partition, offset, payload and received-at columns, with the event id unique, of native `uuid` type, and the payload of type `jsonb`

### Requirement: Only events in the shared contract are accepted
Answering SHALL turn a record's value into an event only when the record's type header names one of the ingester's event records in `ingester-api`. A type header that names any other class, including JDK classes, SHALL be treated as a deserialization failure: that class SHALL NOT be instantiated, and nothing SHALL be recorded for that record.

#### Scenario: A type outside the contract
- **WHEN** a record arrives on `source.fetch-failed` whose type header names a class that is not an ingester event record, either an application class or a JDK collection class, and a valid record with the same key follows it
- **THEN** no inbox row is recorded for the first record, and the following record's row appears

### Requirement: Events published before Answering first starts are not missed
Answering SHALL consume as one consumer group. When that group has no committed offset for a partition, it SHALL start from the earliest offset, so events published before Answering first started are recorded too.

#### Scenario: Event produced before the group first joins
- **WHEN** a record is produced to a topic partition for which Answering's consumer group has no committed offset, and Answering then starts consuming it
- **THEN** that record's `event_inbox` row appears
