# Proposal

Implements #8 (E1: Answering handles bad messages and outages). Parent epic: #1 (E1: Walking skeleton), user stories 34 and 35.

## Why

#7 put a listener on `source.fetch-failed` that records each event in `event_inbox`. It still runs on Spring Kafka's default error handler, so two things can go wrong:
- **A good event can be lost.** The default handler gives up on any failing record after a few quick attempts, so a database outage longer than a few seconds drops the event and the partition moves on.
- **Poison records are dropped silently.** A record that can't be read is logged and skipped, with no dead-letter copy and no counter.

System design §3.1 needs the opposite on both counts. Nothing may overtake an earlier event for the same key, so every ordinary failure has to wait and retry. A record that can never be read must leave the partition at once, but it has to be kept, so someone can look at it.

E2's loader will depend on every event reaching the inbox, so this has to land before E2 starts.

## What Changes

- **Poison records are dead-lettered at once.** A poison record is one that can't be read as an ingester event:
  - its value can't be deserialized, including a type header outside the contract (#7)
  - its value is null: kafka-clients never calls the deserializer for one, so the listener catches it
  - its `X-Event-Id` header is missing or isn't a UUID

  Each one is sent, without retrying, to `{topic}.dlt` with its original key, value bytes and headers. A Micrometer counter, tagged with the source topic, is incremented. The partition then moves on to the next record.
- **The event-id check moves into deserialization.** The value deserializer checks `X-Event-Id` before it builds the event. A bad header is then the same deserialization failure as a bad value, which the epic and ADR 0022 already send to the dead-letter topic. The listener no longer throws `IllegalArgumentException` for a bad header. A null value, which never reaches the deserializer, is caught at the top of the listener and takes the same path.
- **Every other failure is retried without limit**, for example the database being down. The backoff is exponential with a cap, and such a record is never dead-lettered. The partition waits, and once the failure clears the event is recorded exactly once. Every failed attempt logs at `WARN` and increments a retry counter, so a stalled partition is noticed.
- **Answering creates `source.fetch-failed.dlt` itself** at startup. The broker creates no topics on its own, and the topic's writer owns it. If Kafka was down at startup, the first failed dead-letter send creates the topic, so no restart is needed.
- **A dead-letter-only sender.** Answering's single `KafkaTemplate` refuses to send to any topic whose name doesn't end in `.dlt`, and it refuses the callbacks that hand out the raw producer. Its presence keeps Boot from creating a general-purpose template. Its timeouts are a few seconds, like the ingester's.
- **Compose smoke check:** it also checks that `source.fetch-failed.dlt` exists.
- **Docs:**
  - System design §18: Answering may consume, and may produce only to `*.dlt` topics. Stage 2 Kafka access control has to match, including permission to create `*.dlt` topics.
  - System design §3.1 consumer bullet: it names the kinds of poison record, the dead-letter-only sender, the counters and the retry without limit.
  - System design §3.4: Answering's startup waits up to 30 s for Kafka before going on without it.
  - `engineering-decisions.md`: the outbox row's last sentence, which says "a dead-letter topic takes only messages that cannot be deserialized", gets the same clarification.
  - `backend-patterns-template.md` §10: "bounded retries" becomes "retries without limit", because it contradicts §3.1 and ADR 0022.
  - The C4 artifact: check whether Answering is drawn as consume-only, and republish it if so.

## Capabilities

### New Capabilities

- `answering/consumer-failures`: how Answering's event consumer treats a record it can't record:
  - poison records go straight to the topic's dead-letter topic, and a counter is incremented
  - each failed attempt of a retried record is logged and counted
  - the next record on the partition is still handled
  - other failures are retried without limit and never dead-lettered
  - Answering creates the dead-letter topics and produces to nothing else

### Modified Capabilities

None. `answering/event-inbox` still holds as written: a type outside the contract is still not recorded, and the next record is. Where that record goes now is part of the new capability.

## Not in this change

- **Replaying or inspecting dead-lettered records.** There is no tool or endpoint for either. The Daily summary's count of dead-lettered messages comes in E10.
- **Kafka health, consumer lag and inbox depth metrics.** engineering-decisions lists them for Answering, but they belong to later monitoring work. This change adds only the dead-letter and retry counters.
- **Routing the counter to an alert.** As with the outbox's stuck-record counter, where the alert goes is not assigned yet.
- **The loader's parking of failing Instruments (E2).** That covers failures after the inbox, not failures in the listener.
- **Stage 2 Kafka access control.** This change only documents what it must allow.
- **Pausing the database, as the ticket's AC3 words it.** The outage test cuts the database's network through Toxiproxy instead. A paused PostgreSQL hangs JDBC rather than failing it, so the retry path would never run (design D7). The outcome AC3 asks for is unchanged.
- **Changing ADR 0022.** Its rule, that a dead-letter topic takes only messages that can't be deserialized, still holds, because a bad `X-Event-Id` now fails deserialization, and so does a null value. The owner delegated this reading, and it was decided on 2026-11-29: epic #1, story 34, already names the header case, and the ADR's rule holds as written.

## Relies on

- ADR [0022](../../../docs/adr/0022-events-over-kafka-with-version-bundles.md): `X-Event-Id` deduplication, a listener that only records to the inbox, and a dead-letter topic only for messages that can't be deserialized.
- ADR [0019](../../../docs/adr/0019-two-deployables-ingester-and-answering.md): the deployables never call each other, and writing to Answering's own dead-letter topic is not a call to the ingester.
- ADR [0011](../../../docs/adr/0011-staged-hosting-and-data-restriction.md): event publishing goes through ports. This change adds no domain-facing publisher. Dead-lettering is transport plumbing in the application layer, and no domain code sends it anything.
- System design §3.1 (consumer, ordering by key), §3.4 (Answering keeps running when Kafka is down) and §18 (what each deployable may do on Kafka).
- engineering-decisions: the Kafka/outbox row and the observability row ("the dead-letter counter on Answering").
- The ArcPay reference §7, "Compliance: ErrorHandlingDeserializer + DLT". We depart from it in two ways: there are no bounded retries before the dead-letter topic, and only deserialization failures are non-retryable.
- learning.md, Tests: use Toxiproxy rather than `docker pause` for outages, wait for a same-key sentinel, and pass a different address as its own argument rather than repeating an option.

## Impact

- **Modules:** `answering/answering-app` only:
  - consumer configuration (the event-id check in the deserializer, the error handler and backoff)
  - the dead-letter producer and its topic
  - the listener's header parsing
  - `application.yml`
  - test fixtures (an outage database behind Toxiproxy, and a context helper that takes its address)
  - unit and integration tests
- **Contract:** none. `ingester-api` is unchanged.
- **Runtime:**
  - Answering now produces to Kafka, to `source.fetch-failed.dlt` only, and creates that topic at startup.
  - A database outage now stalls the affected partitions instead of dropping records.
- **Docs:** system design §3.1 and §18, `engineering-decisions.md`, `backend-patterns-template.md` §10, `scripts/compose-smoke.sh`, and possibly the C4 artifact.
