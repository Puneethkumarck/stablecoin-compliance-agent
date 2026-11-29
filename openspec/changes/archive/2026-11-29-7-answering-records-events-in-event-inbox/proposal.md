# Proposal

Implements #7 (E1: Answering records events in event_inbox). Parent epic: #1 (E1: Walking skeleton).

## Why

Answering learns about everything in the Library through events from the ingester, and system design §3.1 has the listener do only one thing: record each event once in `event_inbox`. Loading is then driven from Answering's own database, so a lost or doubled event can't corrupt the Library. #5 put `source.fetch-failed` on the wire and froze its format as a fixture. This change takes it off the wire, so E2's loader has rows to claim. #8 builds on it for poison messages and outages.

## What Changes

- **Spring Kafka and JPA in Answering.** Until now it has had only JDBC and an unused `spring.kafka.bootstrap-servers` entry. Hibernate validates the schema against Flyway, and open-in-view is off.
- **A Kafka listener in Answering's application layer** for `source.fetch-failed`:
  - It sits behind an error-handling deserializer. The JSON delegate accepts only a type header naming one of `ingester-api`'s event records, because Spring Kafka's trusted packages always include `java.lang` and `java.util`.
  - It runs in Answering's single consumer group, and a new group starts from the earliest offset.
  - It reads the event id, topic, key, partition and offset from the record and hands them to a domain handler. It has no persistence logic of its own.
- **A domain handler, "record inbox event"**, with `@Transactional`. It stamps the received-at time and writes through an inbox repository port.
- **A package-private JPA adapter** for that port. Its insert does nothing when the event id is already present: a single `INSERT … ON CONFLICT DO NOTHING` statement, never a check followed by an insert.
- **Migration `V2__7_create_event_inbox.sql`** creates `event_inbox` with these columns:
  - the event id, native `uuid` and unique
  - the topic, record key and event type
  - the Kafka partition and offset
  - the payload as `jsonb`
  - received-at
  
  There is no `tenant_id` or `generation_id`, and the loader's claim, attempts and parked columns are left to E2.
- **A new architecture rule:** application-layer code must not use persistence APIs (JPA, JDBC, Spring Data). It runs in both deployables and has a negative fixture, so "the listener contains no persistence logic" is enforced rather than reviewed.
- **Test support:** Answering's shared test containers create the ingester's topics before any context starts, because the broker never creates topics on its own and Answering doesn't own this one.
- **Docs:** E1's "Done when" in `docs/plan/epics.md` becomes the tested chain: #5's publish test, the wire-format fixture, this change's replay test and the Compose smoke check.

## Capabilities

### New Capabilities

- `answering/event-inbox`: how Answering records the ingester's events:
  - one `event_inbox` row per event id, carrying the topic, key, event type, partition, offset, payload and received-at time
  - redelivery skipped
  - only events the shared contract trusts are accepted
  - the listener doesn't miss events published before Answering first started

### Modified Capabilities

- `build/architecture-rules`: adds the requirement that application-layer code does not use persistence APIs, in both deployables, with its negative test.

## Not in this change

These belong to #8:

- Dead-letter topics, the dead-letter counter and creating `source.fetch-failed.dlt`.
- Handling a missing or non-UUID `X-Event-Id`.
- Retrying other failures without limit.
- The system design §18 amendment.

Until #8, Spring Kafka's default error handler applies. It skips an undeserializable record after logging it, and gives up on any other failing record after a few quick attempts. Answering has no production traffic before E2, and #8 is the next ticket on this path.

Also out of scope:

- The loader's columns and the loader itself (E2).
- Any other event's listener. Each one arrives with its epic.
- Kafka health and lag metrics.

## Relies on

- ADR [0019](../../../docs/adr/0019-two-deployables-ingester-and-answering.md): the deployables never call each other, and Answering depends on `ingester-api` only.
- ADR [0022](../../../docs/adr/0022-events-over-kafka-with-version-bundles.md): events over Kafka, `X-Event-Id` deduplication, a listener that only records to the inbox, and a database-driven loader.
- ADR [0010](../../../docs/adr/0010-shared-library-tenant-scoped-user-data.md): `tenant_id` goes only on tenant data, so the operational `event_inbox` has none.
- ADR [0011](../../../docs/adr/0011-staged-hosting-and-data-restriction.md): persistence goes through a domain port.
- System design §3.1 (transport and consumer) and §3.2 (`source.fetch-failed` is keyed by Official source).
- engineering-decisions: the Kafka/outbox row, the JPA rows (open-in-view `false`, `ddl-auto: validate`, JSON columns) and the UPSERT row. This change departs from the UPSERT row on purpose, as explained in design D5.
- coding-standards: the native `uuid` mapping.
- The ArcPay reference §6 (consumer group and trusted packages).

## Impact

- **Modules:**
  - `answering/answering-app`: dependencies, configuration, domain model, port and handler, listener, JPA adapter, migration and tests.
  - Both deployables' `ArchitectureRules` and their negative fixtures.
- **Contract:** none. `ingester-api` is read, not changed, and its test fixtures become a test dependency of Answering.
- **Runtime:** Answering joins consumer group `answering` on `source.fetch-failed`.
- **Database:** one new table in Answering's database.
