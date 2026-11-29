# Proposal

Implements #6 (E1: Outbox survives Kafka failures). Parent epic: #1 (E1: Walking skeleton).

## Why

#5 put the ingester's events on the namastack outbox, with namastack's default retry: 3 retries, then the record is marked failed for good. Per-key ordering rests on a default nobody set explicitly. Under those settings a Kafka outage of a few seconds makes a record give up. A record that gave up blocks its key for good, and if it were ever cleared, later events for the same Instrument would overtake it. That is exactly the corruption system design §3.1 and ADR 0022 rule out. This change sets and proves the production behaviour before E2 sends Library data through the outbox: Kafka trouble delays events but never loses or reorders them, and a stuck record is noticed.

## What Changes

- **Retries without limit:** production configuration sets `namastack.outbox.retry.max-retries` to `2147483647` (`Integer.MAX_VALUE`), the encoding system design §3.1 already records. The backoff is exponential and capped at 60 s.
- **Ordering pinned:** `stop-on-first-failure: true` is set explicitly rather than inherited from namastack's default. A failing record then holds back later records with the same key.
- **No duplicate after an outage:** the producer's own delivery and blocking timeouts are set shorter than the handler's synchronous wait (still 10 s, as system design §3.1 says). A send the handler reports as failed has then really been abandoned by the producer, and does not arrive later beside the retry. The wait becomes a setting, so tests can shorten it. A startup check refuses a delivery timeout that isn't shorter than the wait. The setting, the check and the `Clock` used by the alert are not in the ticket's text, but they support its first criterion ("delivered exactly once") and third.
- **Stuck-record alert:** once a record has been failing for longer than a configurable time (default 5 minutes), each further failed attempt logs at `ERROR` and increments a counter metric. The alert is not routed anywhere else; no epic owns that yet.
- **Test profile:** the backoff is in milliseconds. The test profile never overrides the retry limit.
- **Test infrastructure:** a Toxiproxy container in the ingester's test fixtures, in front of a broker dedicated to the outage tests. It cuts Kafka off without changing its address. `FreshDatabaseContext` can point a fresh context at that broker.
- **Docs:**
  - a PRD §9 row for the Toxiproxy image
  - the stale "until #6" comment in `application.yml`
  - system design §3.1 gains the stuck-record defaults and the producer-timeout rule. This adds detail without changing a decision.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `ingester/event-publishing`: adds requirements that a record is retried without limit through a Kafka outage and delivered once, that a failing record holds back later records with the same key, that a record failing past a set time raises an error log and a metric, and that the production configuration has no retry limit and a 60 s cap.
- `build/test-infrastructure`: adds a requirement for a way to make Kafka unreachable in a test without changing its address.

## Not in this change

- Routing the stuck-record alert to a pager, the Daily summary or any other channel. No epic owns that yet.
- Exposing a metrics endpoint. The ingester's management port still exposes only `health`.
- The consumer side: Answering's retries and dead-letter topic (#7, #8).
- Telling permanent errors from transient ones. Every handler failure is retried, including a record with no event id in its context (which can only come from a bug). The stuck-record alert covers those too.

## Relies on

- ADR [0022](../../../docs/adr/0022-events-over-kafka-with-version-bundles.md): the outbox retries without a limit, unlike the ArcPay reference.
- ADR [0019](../../../docs/adr/0019-two-deployables-ingester-and-answering.md): the ingester serves no API, so the alert is a log and a metric, not an endpoint.
- System design §3.1 (transport): a 10 s synchronous send, exponential backoff capped at 60 s, no retry limit, the alert after a set time, and per-key ordering by Official identifier or Official source.
- ArcPay reference (`docs/reference/arcpay-events-outbox-kb.md`) §3 (handler) and §4.3 (record lifecycle). We depart from its limit of 5 retries on purpose.
- The #5 design (archived `2026-11-29-5-ingester-publishes-source-fetch-failed-through-the-outbox`), D2 and D12: the `Integer.MAX_VALUE` encoding, confirmed by the owner, and test isolation on the shared broker.
- testing-standards: integration tests in `src/integration-test` on Testcontainers, `should*` names, and a single recursive-comparison assertion.
