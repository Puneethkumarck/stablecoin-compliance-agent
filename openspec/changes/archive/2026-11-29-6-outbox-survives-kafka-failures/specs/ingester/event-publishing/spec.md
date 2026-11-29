# Spec Delta

## ADDED Requirements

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
