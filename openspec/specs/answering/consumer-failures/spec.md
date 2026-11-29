# answering/consumer-failures Specification

## Purpose

How Answering's event consumer treats a record it cannot record. A poison record never blocks a partition and is kept on a dead-letter topic. A good event is never lost or overtaken, however long an outage lasts (system design §3.1).

## Requirements

### Requirement: A record that cannot be read as an event is dead-lettered at once
Answering SHALL send a poison record, without retrying it, to the dead-letter topic named after its topic with `.dlt` appended. The copy SHALL keep the original key, value bytes and headers. A poison record is one whose value is missing or can't be deserialized into an ingester event (including a type header outside the contract), or whose `X-Event-Id` header is missing or isn't a UUID. Nothing SHALL be recorded in `event_inbox` for it.

#### Scenario: A value that cannot be deserialized
- **WHEN** a record whose value bytes are not a valid ingester event arrives on `source.fetch-failed`
- **THEN** a record with the same key and the same value bytes appears on `source.fetch-failed.dlt`, and no `event_inbox` row is recorded for it

#### Scenario: A record with no value
- **WHEN** a record with a key, a valid `X-Event-Id` header and a null value arrives on `source.fetch-failed`
- **THEN** a record with the same key, a null value and the same `X-Event-Id` header appears on `source.fetch-failed.dlt`, and no `event_inbox` row is recorded for it

#### Scenario: No event id header
- **WHEN** a record with a valid `SourceFetchFailed` value but no `X-Event-Id` header arrives on `source.fetch-failed`
- **THEN** a record with the same key and the same value bytes appears on `source.fetch-failed.dlt`, and no `event_inbox` row is recorded for it

#### Scenario: An event id that is not a UUID
- **WHEN** a record with a valid `SourceFetchFailed` value and an `X-Event-Id` header that isn't a UUID arrives on `source.fetch-failed`
- **THEN** a record with the same key, the same value bytes and the same `X-Event-Id` header appears on `source.fetch-failed.dlt`, and no `event_inbox` row is recorded for it

### Requirement: Each dead-lettered record is counted
Answering SHALL increment a Micrometer counter, tagged with the source topic, once for each record it has sent to a dead-letter topic.

#### Scenario: The counter follows the dead-letter topic
- **WHEN** one poison record of each kind (undeserializable value, null value, missing `X-Event-Id`, non-UUID `X-Event-Id`) arrives on `source.fetch-failed`, and each lands on `source.fetch-failed.dlt`
- **THEN** the dead-letter counter tagged with topic `source.fetch-failed` has risen by one for each of them

### Requirement: A poison record does not block its partition
After dead-lettering a poison record, Answering SHALL go on to the next record on the same partition and handle it as usual.

#### Scenario: A valid record after each poison record
- **WHEN** a poison record of each kind arrives on `source.fetch-failed`, each followed by a valid record with the same key
- **THEN** each valid record's `event_inbox` row appears

### Requirement: Any other failure is retried without limit and never dead-lettered
When recording a record fails for any reason other than it being a poison record, for example because the database is unreachable, Answering SHALL retry it without limit, with exponential backoff up to a configured cap. It SHALL NOT dead-letter the record or move past it while it is failing. Once the failure clears, the event SHALL be recorded exactly once.

#### Scenario: The database is unreachable, then returns
- **WHEN** Answering's database becomes unreachable, a valid record arrives on `source.fetch-failed`, and the database stays unreachable for several backoff intervals before it returns
- **THEN** while the database is unreachable no row exists and the retry counter rises, and once the database is back exactly one `event_inbox` row appears for the record's `X-Event-Id`, and the record never appears on `source.fetch-failed.dlt`

### Requirement: Each failed attempt of a retried record is visible
Answering SHALL log each failed delivery attempt of a record it is retrying, with its topic, partition, offset and attempt number, and SHALL increment a Micrometer counter tagged with the topic for each one.

#### Scenario: Attempts during an outage
- **WHEN** a valid record fails to be recorded because the database is unreachable
- **THEN** the retry counter tagged with topic `source.fetch-failed` rises with each failed attempt

### Requirement: A poison record is not skipped when the dead-letter topic can't be written
If sending a poison record to its dead-letter topic fails, Answering SHALL NOT move past the record. It SHALL try to dead-letter it again rather than drop it.

#### Scenario: The dead-letter send fails
- **WHEN** sending a poison record to its dead-letter topic fails
- **THEN** the record's offset is not committed, and Answering tries to dead-letter it again

#### Scenario: The dead-letter topic is missing when a poison record arrives
- **WHEN** a poison record arrives and its dead-letter topic does not exist, for example because Kafka was unreachable when Answering started
- **THEN** Answering creates the dead-letter topic and the record lands on it, without a restart

### Requirement: Answering creates the dead-letter topics it writes
Answering SHALL create `source.fetch-failed.dlt` at startup, because the broker creates no topics on its own and the topic's writer owns it.

#### Scenario: Answering starts against a broker without the topic
- **WHEN** Answering starts against a broker that has `source.fetch-failed` but no `source.fetch-failed.dlt`, with topic auto-creation off
- **THEN** `source.fetch-failed.dlt` exists

#### Scenario: The local stack
- **WHEN** the local system has been started with `docker compose up`
- **THEN** the Compose smoke check finds the topic `source.fetch-failed.dlt`

### Requirement: Answering produces only to dead-letter topics
Every Kafka send Answering makes SHALL go through its dead-letter sender, which SHALL refuse any topic whose name does not end in `.dlt` and SHALL refuse the callbacks that hand out the raw producer (system design §18). This is an in-process guard: the template's producer factory stays reachable, because the dead-letter recoverer reads it, and Stage 2 Kafka access control is what enforces the rule.

#### Scenario: A send to a topic that is not a dead-letter topic
- **WHEN** Answering's dead-letter sender is asked to send a record to `source.fetch-failed`
- **THEN** the send is refused with an error, and nothing is written to that topic

#### Scenario: No general-purpose sender in the running application
- **WHEN** Answering has started
- **THEN** the only Kafka sender it offers refuses a send to `source.fetch-failed`
