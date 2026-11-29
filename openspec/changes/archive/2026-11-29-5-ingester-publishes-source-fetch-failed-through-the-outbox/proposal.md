# Proposal

Implements #5 (E1: Ingester publishes source.fetch-failed through the outbox). Parent epic: #1 (E1: Walking skeleton).

## Why

Every later event from the ingester (`library.version-parsed`, the rebuild events, `source.fetch-succeeded`, `snapshot.held-back`) travels the same way: written in the same transaction as the pipeline state change it describes, then sent to Kafka. If that path has a wrong transaction boundary or a missing event id, Answering is silently corrupted later, so it is built and proved now with one real event, before E2 sends Library data through it. #6, #7 and #8 all build on it, and #7 replays the wire-format fixture this change captures.

## Namastack check (gate)

The ticket says to confirm three things before any outbox code is written. All three were checked on 2026-11-29 against the published 2.0.0 jars, which are the latest release on Maven Central (2026-11-20):

| Check | Result | Evidence |
|---|---|---|
| A release runs on Spring Boot 4.2 | **Yes: 2.0.0** | Its Gradle module metadata builds against `spring-boot-dependencies` 4.2.0. Jackson 3 (`tools.jackson`) is used for payloads |
| It can retry without limit | **Yes, with one setting** (confirmed by the owner, design D2) | There is no "unlimited" flag. A record gives up only when `failureCount > maxRetries`, and `namastack.outbox.retry.max-retries` takes any positive `int` with no upper bound. Set to `2147483647` with a 60 s cap, a record would take about 4,000 years to give up |
| Later records with the same key wait behind a failing one | **Yes, by default** | `namastack.outbox.processing.stop-on-first-failure` defaults to `true`. The poll query takes a key's record only when no earlier uncompleted record with that key exists, whatever its status or retry time |

The gate passes, so the ticket goes ahead and nothing is raised on #1. Version 2.0.0 is pinned and recorded in PRD §9.

## What Changes

- **namastack outbox 2.0.0** (`io.namastack:namastack-outbox-starter-jdbc`) and Spring Kafka in the ingester. `namastack-outbox-kafka`, namastack's own Kafka handler, is not used. The ticket asks for our own handler.
- **In `ingester-api`:**
  - the `source.fetch-failed` event record, carrying the Official source, the time and the reason, with its `TOPIC` constant
  - the value type it needs (the Official source)
  - the event header names, starting with `X-Event-Id`
  - the event family that later events will join
  - all of it free of Spring and Jackson, like `answering-api`
- **In the ingester's domain:** the `EventPublisher` port, `publish(event)`.
- **In the ingester's infrastructure, all package-private:**
  - **The publisher:** requires an existing transaction, mints a fresh event id per publish, keys each record by its event family and schedules it on the outbox. Source events are keyed by Official source, Instrument events by Official identifier and rebuild events by rebuild id.
  - **The outbox handler:** sends each record to its event's topic, synchronously with a 10 s timeout. The record carries the `X-Event-Id` header and the JSON type header. A failure is rethrown, so namastack retries.
  - **The topic declaration:** `source.fetch-failed` is created by the ingester, with three partitions as a recorded placeholder.
- **A Flyway migration** creates the three outbox tables with the `ingester_` prefix. namastack's own schema initialization is off in every profile, and the outbox is explicitly ordered after migration. Completed records are deleted by default, and a property keeps them for tests.
- **A wire-format fixture** holds the key, the full header set and the value bytes of a real `source.fetch-failed` record, with the bytes protected from line-ending conversion. It lives in `ingester-api`'s test fixtures, because Answering can depend on `ingester-api` but never on the ingester app (ADR 0019), and it is ready for #7 to replay.
- **Docs:** the namastack row in PRD §9, and the sentence in system-design §3.1 that still says the namastack version is to be confirmed.

## Capabilities

### New Capabilities

- `ingester/event-publishing`: how the ingester's events reach Kafka:
  - only with the transaction that produced them, with a missing transaction rejected
  - one record per publish, with key, event id header, type header and JSON payload
  - outbox tables owned by Flyway and never touched before migration
  - topics created by the ingester
  - the wire format captured as a fixture for consumers

### Modified Capabilities

- `build/dependency-versions`: the "PRD §9 records the confirmed versions and checks" requirement gains a scenario for the namastack outcome: which release was chosen and how each of the three checks was confirmed.

## Relies on

- ADR [0019](../../../docs/adr/0019-two-deployables-ingester-and-answering.md): two deployables, the `-api` contract module, and why the fixture lives in `ingester-api`
- ADR [0022](../../../docs/adr/0022-events-over-kafka-with-version-bundles.md): events over Kafka through the namastack outbox, keys, `X-Event-Id`, unlimited retries
- ADR [0011](../../../docs/adr/0011-staged-hosting-and-data-restriction.md): event publishing through a domain port
- System design §3.1 (transport), §3.2 (event catalogue: `source.fetch-failed` is keyed by Official source and carries the time and reason)
- ArcPay reference (`docs/reference/arcpay-events-outbox-kb.md`) §2, §3, §4, §6 and §7, including the §8 note on namastack and Flyway ordering. Where it differs from namastack 2.0.0 (property names, schema columns and indexes), the 2.0.0 jar wins.

## Not in this change

- **Retry tuning and its proof: #6.** That covers the unlimited retry limit in production, the 60 s cap, the millisecond test backoff, the stuck-record log and metric, the Kafka-outage test and the same-key ordering test. This change sets only what publishing needs. It leaves namastack's retry defaults (3 retries) in place and records the 2.0.0 settings #6 will use (design D2).
- **Answering's listener, `event_inbox` and the fixture replay test: #7.** Dead-letter handling: #8.
- **A production caller of `publish`.** No fetcher exists until E2's Cellar fetcher. Tests publish inside their own transaction.
- **Every event except `source.fetch-failed`.** Each arrives with the epic that raises it. The key rules for Instrument and rebuild events are set now, so those events only need adding to the family.
- **The real partition count for `source.fetch-failed`.** Three is a placeholder until the volume is known.
