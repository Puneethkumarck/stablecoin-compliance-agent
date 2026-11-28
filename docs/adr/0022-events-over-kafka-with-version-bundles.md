# The ingester publishes events over Kafka through a transactional outbox, and each event points to a Version bundle

The ingester tells Answering about parsed Versions, rebuilds, fetch results and Held back Snapshots through events on Kafka. Each event is written with the namastack transactional outbox, in the same transaction as the pipeline state change it describes, so the two can never disagree after a crash. The pattern follows the ArcPay reference ([copy](../reference/arcpay-events-outbox-kb.md)): a generic `EventPublisher` port in the domain, a publisher that must run inside the caller's transaction, a handler that sends to Kafka and retries with backoff, an `X-Event-Id` header for skipping duplicates, and event classes in a shared contract module. Version events are keyed by Official identifier, so one Instrument's events stay in order; source events are keyed by Official source and rebuild events by rebuild id.

A whole Version is far larger than a Kafka message should be and must go live all at once. So `library.version-parsed` is small: it carries the Version identity ([0020](0020-version-identity-is-normalised-text-fingerprint.md)) and points to a **Version bundle**, one immutable file in object storage holding the Version's Provisions, Passages, Cross-references, Effective dates, Amendment targets and embeddings. Answering fetches the bundle, checks its Fingerprint and loads the Version in one transaction.

Answering's listener only records each event in an inbox table. A loader driven by Answering's database then processes each Instrument's events in order, and parks an Instrument whose event fails, so a later Version is never loaded over a missing one. We depart from the ArcPay reference in two places for the same reason: the outbox retries without a limit, and a dead-letter topic is used only for messages that cannot be deserialized.

## Considered Options

- **An HTTP event feed polled by Answering, with no broker:** rejected by the owner. It needs no new infrastructure at this volume, but it keeps a direct connection between the services, and later consumers such as change alerts could not subscribe.
- **One event per Provision or Passage:** rejected. Answering would have to assemble partial Versions, and one lost event would stall a Version.
- **One large event with a raised Kafka size limit:** rejected. Every consumer and the dead-letter topic would need the same limit.

## Consequences

This reverses two engineering decisions: the outbox (engineering ADR-006) is adopted, and a broker joins the stack. Spring Cloud Stream stays unused; producers and consumers are plain Spring Kafka.

A rebuild is the same events tagged with a rebuild id, loaded into a new Generation. Kafka orders events within one Instrument but cannot tell Answering that it has received every Version, so the ingester ends a rebuild with a **manifest** listing every Version identity, and Answering checks it before a Reviewer can approve the switch.

Source freshness, failed fetches and Held back Snapshots travel as events too, so the Daily summary needs nothing from the ingester at run time. If Kafka or the ingester is down, Answering keeps answering from what it has loaded, and sources drift to stale on Answers, which is the correct signal.

Bundles and manifests are derived data: they can be regenerated from the Archive ([0001](0001-archive-is-source-of-truth.md)). The ingester computes the Passage embeddings and ships them in the bundle; Answering refuses a bundle whose embedding model differs from the one it uses for Questions ([0021](0021-self-hosted-embedding-model.md)). See [system design](../design/system-design.md) §3 and §7.
