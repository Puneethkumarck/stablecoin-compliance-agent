# Spec Delta

## ADDED Requirements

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
