# System Design

| | |
|---|---|
| **Status** | Draft v2: decisions agreed one at a time in the design sessions of 2026-11-27. v2 replaces the Library query API of v1 with events from the ingester, and folds in the scaling decisions |
| **Related** | [PRD](../PRD.md) · [Domain glossary](../../CONTEXT.md) · [ADRs](../adr/) · [Engineering standards](../standards/README.md) · [ArcPay outbox reference](../reference/arcpay-events-outbox-kb.md) · [C4 model](https://claude.ai/artifact/EWVZRBkTtqdFEqPCcgxmgL) · [Scaling design](https://claude.ai/artifact/LLTTzSTTSebKkLRWyfZBJ6) |

Terms are used as defined in the [domain glossary](../../CONTEXT.md).

**The shape in one paragraph.** The **ingester** fetches official texts into the Archive, parses them and publishes an event for each parsed Version. **Answering** consumes those events, loads each Version into its own database, and does everything a person sees: search, review, Questions, Answers and records. The two never call each other. Claude's speed and rate limit, not the database, set latency and capacity, so the performance work is in the answer pipeline.

---

## 1. Deployables

The backend is **two deployables**:

| Deployable | Does |
|---|---|
| **Ingester** | Scheduled fetching from Official sources into the Archive, the pipeline (Quality checks, parsing, versioning, Amendment targets, embeddings), rebuilds, and publishing events. It serves no API |
| **Answering** | Holds and serves the Library, owns review state, and is the API used by the web app: login, Questions, Answers, Answer records, Profiles |

Why: they have opposite load profiles. Ingestion is scheduled batch I/O and parsing, and a full rebuild re-parses and re-embeds the whole Archive. Answering is user-facing, and each Answer makes many model calls. Separate deployables keep the heavy parsing and embedding away from answering, and each deploys and scales on its own.

Recorded in [ADR 0019](../adr/0019-two-deployables-ingester-and-answering.md).

## 2. Data ownership

Each deployable has **its own database**, and neither reads or writes the other's.

| Database | Holds |
|---|---|
| **Answering DB** | The Library (Instruments, Versions, Provisions, Passages, embeddings, Cross-references, citability timeline, Generations), review state (Review status, Review log), Source freshness, and tenant-scoped data (Questions, Answer records, Profiles, users, sessions) |
| **Ingester DB** | The record of Snapshots, the pipeline's processing state, and the outbox tables |

Library tables carry no tenant column ([ADR 0010](../adr/0010-shared-library-tenant-scoped-user-data.md)). Search, the As-of date filter, review state and Answer records are in one database again, as [ADR 0008](../adr/0008-hybrid-retrieval-in-postgres.md) originally assumed.

## 3. Events between the deployables

The ingester tells Answering about everything through **events on Kafka**, published with the **namastack transactional outbox**. The pattern follows the ArcPay reference ([copy](../reference/arcpay-events-outbox-kb.md)). Recorded in [ADR 0022](../adr/0022-events-over-kafka-with-version-bundles.md).

### 3.1 Transport

- **Domain port:** the ingester's domain calls `EventPublisher.publish(event)` and knows nothing of Kafka, topics or serialization.
- **Write side:** a package-private `OutboxEventPublisher` runs with `@Transactional(propagation = MANDATORY)`, so the outbox row and the pipeline state change commit together or not at all. It calls `outbox.schedule(event, key, context)` with a fresh event id in the context.
- **Drain side:** a package-private `@OutboxHandler` sends each record with `KafkaTemplate` synchronously (10 s timeout). On failure it rethrows, and namastack retries with exponential backoff capped at 60 s, **with no retry limit**, and an alert once a record has been failing longer than a set time. This departs from ArcPay's limit of 5 retries: here a record that gave up would let later events for the same Instrument overtake it.
  - **No copy from the producer:** the producer's `delivery.timeout.ms` must be below the handler's 10 s wait (`sca.outbox.send-timeout`), and startup fails otherwise. A send the handler reports as failed after waiting has then been given up by the producer, so it can't arrive later beside its retry. Delivery is still at least once (an acknowledgement can be lost, or the handler can be interrupted during its wait), which the consumer's `X-Event-Id` check covers. Stage 1 values: `max.block.ms` 3 s, `request.timeout.ms` 4 s, `delivery.timeout.ms` 5 s.
  - **Stuck-record alert:** once a record has been failing for longer than `sca.outbox.stuck-after` (5 minutes by default), measured from when it was published, each further failure logs at `ERROR` and increments the counter `sca.outbox.records.stuck`, tagged by topic. Routing the alert anywhere else is not assigned yet.
  - **Ordering** relies on `processing.stop-on-first-failure: true`, set explicitly: a failing record holds back every later record with the same key.
- **Key:** the Instrument's **Official identifier** (or the Official source for source events), so all events for one Instrument land on one partition, in order.
- **Topic:** each event record carries a `public static final String TOPIC`, named `{entity}.{kebab-past-tense}`.
- **Event id:** carried as the `X-Event-Id` header, the consumer's key for skipping duplicates.
- **Contract:** event records live in `ingester-api`, so both sides compile against the same classes and the JSON type header resolves without a schema registry.
- **Consumer (Answering):** plain Spring Kafka (`@KafkaListener`) with `ErrorHandlingDeserializer`. The listener does one thing: it records the event in an **`event_inbox`** table, skipping an event id it has already seen, and commits. A **poison record**, one that can't be read as an ingester event, goes at once to the dead-letter topic `{topic}.dlt`, with its original key, value bytes and headers, and the `sca.inbox.records.dead-lettered` counter rises. A record is poison when its value can't be deserialized (including a type outside the contract), when its value is null, or when its `X-Event-Id` is missing or isn't a UUID. The copy is sent by a dead-letter-only sender, which refuses every topic not ending in `.dlt`, and a failed send is retried rather than skipped. **Every other failure**, for example the database being down, is retried without limit with a capped exponential backoff (1 s doubling to 60 s), so no later event for the key overtakes it. The backoff runs on the consumer thread, so while one record is retried, no partition that consumer owns advances. During a database outage, the expected cause, they would all fail anyway. A record that fails every time stalls the consumer until it is fixed. Each failed attempt logs at `WARN` and raises `sca.inbox.records.retried` (#8). Pausing only the failing partition (Spring Kafka's `ContainerPausingBackOffHandler`) is a Stage 2 option once Answering consumes several topics.
- **Loading is driven by Answering's database**, not by the listener. A loader claims inbox rows with `SKIP LOCKED` and processes each Instrument's events in order. If one fails (missing bundle, bad Fingerprint, failed insert), it is retried, and then that **Instrument is parked**: its later events wait in the inbox, and other Instruments carry on. Parked Instruments appear in the Daily summary. A dead-letter topic alone could not do this, because Kafka would move on to the Instrument's next event and load a later Version over a missing one.
- **Outbox tables:** three tables with a service prefix, created by Flyway (`schema-initialization.enabled: false`). Completed records are deleted in production.
- **Known quirk:** on Spring Boot 4, exclude the Spring Cloud Stream auto-configurations if it reaches the classpath transitively. Spring Cloud Stream itself is not used.

**Version:** namastack outbox **2.0.0** (`namastack-outbox-starter-jdbc`), pinned in #5 and recorded in PRD §9; ArcPay runs 1.6.0 on Boot 4.0.6. Where the ArcPay reference differs from 2.0.0 (property names, schema columns and indexes), 2.0.0 wins:
- The `ingester_` outbox tables follow namastack 2.0.0's Postgres schema.
- The outbox is explicitly ordered after Flyway: a `DependsOnDatabaseInitializationDetector` marks namastack's database-touching beans as depending on database initialization.
- 2.0.0 has no no-limit retry setting, so "no retry limit" is `namastack.outbox.retry.max-retries: 2147483647` (`Integer.MAX_VALUE`). A record gives up only when its failure count exceeds that, which an `INT` count never does.

### 3.2 Event catalogue

| Event | Key | Carries | Answering does |
|---|---|---|---|
| `library.version-parsed` | Official identifier | Version identity and content Fingerprint (§6), bundle location, bundle Fingerprint, parser and normalisation version, embedding model, rebuild id if part of a rebuild | Fetches the bundle and loads the Version (§3.3) |
| `library.rebuild-started` | rebuild id | Rebuild id, start time | Opens a new Generation (§7) |
| `library.rebuild-completed` | rebuild id | Manifest location and Fingerprint | Checks the manifest and computes the rebuild diff (§7) |
| `library.rebuild-abandoned` | rebuild id | Time, reason | Drops the unfinished Generation |
| `source.fetch-succeeded` | Official source | Fetch time (sent even when nothing changed, and only once every Snapshot from that fetch has been published or Held back) | Updates Source freshness (FR-6) |
| `source.fetch-failed` | Official source | Time, reason | Stores it for the Daily summary |
| `snapshot.held-back` | Official identifier | Snapshot, time, reason, rebuild id if part of a rebuild | Stores it for the Daily summary |

### 3.3 Version bundles

A whole Version is far larger than a Kafka message should be, and it must go live all at once.

- When a Version is parsed, the ingester writes a **Version bundle** to object storage next to the Archive, at a path derived from the bundle's own Fingerprint, so writing it twice is harmless and a rolled-back stage leaves nothing wrong behind. It is one immutable file holding the Version's metadata, Provisions, Passages, Cross-references, Effective dates, Amendment targets and embeddings.
- `library.version-parsed` carries only the Version identity, the Official identifier, the bundle's location and its Fingerprint.
- Answering fetches the bundle, checks the Fingerprint, and inserts the whole Version **in one transaction**, together with the recalculated citability timeline (§10). A redelivered event is skipped: same Version identity, same content Fingerprint, same Generation. The same identity with a different content Fingerprint replaces the Version and resets its review (§6).
- Bundles are derived data and can be regenerated from the Archive ([ADR 0001](../adr/0001-archive-is-source-of-truth.md)).
- **Failures:** a bundle that is missing, fails its Fingerprint or fails to insert is retried, then its Instrument is parked (§3.1). Source freshness for that Instrument's source is shown as degraded while it is parked.
- In stage 1 Answering reads bundles from the same local folder the ingester writes, not from the synced bucket.

Rejected: one event per Provision or Passage (Answering would have to assemble partial Versions, and one lost event stalls a Version), one large event with a raised Kafka size limit, and an HTTP event feed polled by Answering (no broker, but a direct connection between the services, and later consumers such as change alerts could not subscribe).

### 3.4 What an outage looks like

If Kafka or the ingester is down, Answering keeps answering from what it has loaded. No `source.fetch-succeeded` events arrive, so sources drift to **stale** on Answers, which is the correct signal. If Kafka is down when Answering starts, startup waits up to `KafkaAdmin`'s operation timeout (30 s) while it tries to create its dead-letter topic, then goes on without it; the topic is created on the first poison record after Kafka returns.

## 4. Entry point and review

**Answering is the only service with an API.** The ingester serves none.

- The web app talks only to Answering, which handles login and every Role (Member, Admin and Reviewer).
- **The browser reaches Answering only through `/answering/` on the web app's own origin.** The web server (nginx in Compose, the Vite dev server in development) forwards `/answering/<path>` to `<path>` at Answering's configured base URL, so Answering needs no CORS and the session cookie (§18) stays first-party. The web app is static files with no application server of its own: a Vite single-page app, not a server-rendering framework (decided by the owner, 2026-11-29, #9).
- **Answering owns review state:** Review status, the Review log and the citability timeline. A review or rejection is a local write and takes effect at once. Event lag can only delay new text arriving; it can never let a Rejected Version be cited.
- The Version identity (§6) keeps reviews attached when events are replayed or the Library is rebuilt.
- The **Daily summary** is put together in Answering from its own database: new and changed Versions, Held back Snapshots, failed fetches, parked Instruments and dead-lettered messages, Versions not yet reviewed past the set age, and Answer records that cited a since-Rejected Version.

## 5. Repository and modules

One repository with one Gradle build:

```
ingester/
  ingester-app/     Spring Boot app (Ingester deployable)
  ingester-api/     java-library: event records with their topics, Version bundle and manifest formats
answering/
  answering-app/    Spring Boot app (Answering deployable), depends on ingester-api
  answering-api/    java-library: public API contract used by the web app
```

Each deployable has its own folder holding its app module and its `-api` contract module. The only dependency that crosses folders is `answering-app` → `ingester-api`.

- There is **no shared domain module**. Each deployable has its own domain model. Answering maps bundle contents into its own domain records (`toDomain`).
- `ingester-api` defines what both sides must agree on: the events, the bundle and manifest formats, and the value types inside them (Provision path, Jurisdiction key, Authority label).
- A contract change breaks the compile on both sides at once, and the two still deploy independently.

## 6. Version identity

A Version's identity is **deterministic**: `Official identifier + legal-text Fingerprint`, where the legal-text Fingerprint is a hash of the **normalised** legal text the parser extracts (not of the Snapshot's raw bytes). No database creates it. Recorded in [ADR 0020](../adr/0020-version-identity-is-normalised-text-fingerprint.md).

- Snapshots that differ only in formatting give the same Version.
- If an Instrument's text returns to wording it had before (A, then B, then A again), the later Version also carries an **occurrence number**, taken from the order of distinct texts in the Archive, so the two periods don't collide.
- **Content Fingerprint.** Each Version also has a second Fingerprint over everything the parser derives besides the text: Effective dates, structure, Amendment targets and Cross-references (not embeddings). When an event arrives with a known identity but a different content Fingerprint, Answering **replaces the Version's contents, sets it back to *not yet reviewed*** and lists it in the Daily summary as "re-parsed, review reset". A review therefore never carries over to dates or structure the Reviewer did not see, and a Version rejected for wrong dates gets a fresh review once they are fixed.
- Review status and the Review log, in Answering, are keyed on this identity. A Version whose legal-text Fingerprint is unchanged keeps its Review status through a rebuild, including *rejected*.
- If a parser change alters a Version's extracted text, it gets a new identity and starts as *not yet reviewed*. The Daily summary lists these as "re-parsed, review reset".
- Answer records store the Version identity plus the Snapshot Fingerprint it was built from, so a Citation traces back to the Archive bytes.
- **Normalisation** (whitespace, quote styles, numbering format) is defined once, carefully, and changed only rarely. Changing it resets reviews across the Library.

## 7. Rebuilds and Generations

Answering's database holds **Generations**. Exactly one is active, and search reads only from it. Library tables carry a `generation_id` column. The ingester runs a rebuild; Answering owns the Generations and the switch.

1. The ingester publishes **`library.rebuild-started`** with a rebuild id.
2. It re-parses the Archive and publishes the usual `library.version-parsed` events, each **tagged with the rebuild id**. Answering loads them into a **new Generation**. Events with different keys are not ordered against each other, so Answering opens the Generation on whichever arrives first, the start event or a tagged Version.
3. Events with no rebuild id are the daily ones. Answering loads each of them into **every Generation it holds**: the active one, any being built, and the one kept for rollback. The ingester never needs to know which Generation is active.
4. When done, the ingester writes a **manifest** to object storage listing every Version identity in the rebuild, and publishes **`library.rebuild-completed`** pointing to it. An abandoned rebuild publishes `library.rebuild-abandoned`.
5. Answering re-checks the manifest each time a tagged Version loads. Once it has everything, it computes the **rebuild diff** against the active Generation (Versions added, removed, re-parsed with review reset). A Reviewer approves, and the switch is one local transaction. The old Generation is kept for rollback.

Library rows are keyed by `(generation_id, Version identity)`, so the same Version can exist in two Generations, and the citability timeline (§10) is calculated per Generation. Review status is keyed by Version identity alone, so it applies in every Generation. Each Generation records the parser, normalisation and embedding model versions it was built with.

The manifest proves completeness: Kafka orders events within one Instrument but cannot tell the consumer that it has received every Version.

**Embeddings are cached** in the ingester by `(Passage text Fingerprint, embedding model)`, so a rebuild re-embeds only Passages whose text changed.

Rejected: no Generations, with a rebuild simply re-sending every Version (it cannot remove a Version that should never have existed, and gives no diff and no rollback); and a schema or partition per Generation (created while the system runs, outside Flyway).

## 8. Ingestion pipeline

The ingester's pipeline is **driven by its database**. There is no workflow engine.

- **Fetch** is per Official source: one adapter per source behind a `SourceFetcher` port (Cellar, Federal Register, govinfo, eCFR), each on its own schedule under ShedLock. A fetcher writes Snapshots to the Archive, records them, and publishes `source.fetch-failed`, or `source.fetch-succeeded` once every Snapshot from that fetch has been published or Held back, so freshness never runs ahead of the text it describes.
- **Processing** is the same for every source. Each new Snapshot gets a `snapshot_processing` row whose stage is stored in a column: Fingerprint check → Quality checks → parse → version → Amendment targets → embed → write bundle → publish. Workers claim rows with `SELECT … FOR UPDATE SKIP LOCKED` and move each one forward a stage at a time.
- **Ordering:** different Instruments run in parallel; one Instrument's Snapshots run in order under a per-Instrument lock. A Held back Snapshot blocks only its own Instrument.
- **Parsing** goes through a `Parser` port chosen by format (Formex, USLM, Federal Register XML, eCFR XML; PDF later).
- **Stages can be repeated safely:** the deterministic identities from §6 give a repeated stage the same Version identity, and a bundle's path comes from its own Fingerprint. Embeddings are read from the cache on a retry, so the bundle comes out identical.
- **Publish** is the last stage: the outbox row is written in the same transaction as the stage change (§3.1).
- **Failures:** temporary ones (timeouts) are retried with backoff. A failed Quality check or parse marks the Snapshot **Held back** and publishes `snapshot.held-back`.
- A **full rebuild** (§7) is the same pipeline fed from the Archive, with events tagged by rebuild id.

The Version **goes live in Answering**, when the consumer loads the bundle in one transaction (§3.3).

## 9. How Instruments come into scope

Three automatic ways in. There are no manual uploads.

1. **Seed catalogue in code:** the core stablecoin Instruments per Jurisdiction (MiCA, GENIUS, the NYDFS 2022 Industry Letter…), each with its Official source, Instrument type and Authority label. Adding one is a reviewed code change.
2. **Discovery queries per source**, run on the fetch schedule: Cellar SPARQL for acts based on or amending a seeded Instrument, Federal Register API searches by agency, CFR part and docket, eCFR parts, and EBA/ESMA Q&As on MiCA articles. New hits go live as *not yet reviewed* ([ADR 0005](../adr/0005-unreviewed-versions-go-live-immediately.md)) and are listed as "newly discovered" in the Daily summary. A fixed mapping in code from Instrument type to Authority label sets their label.
3. **Reference-driven discovery:** while parsing, each Cross-reference is resolved to a target Instrument and Provision path. A target outside the Library is fetched from its Official source, but only the referenced Provisions are kept, each with its depth (1 or 2) from the nearest stablecoin rule. An Act reference stores only title, Official identifier and status. Depth 3 or more is never fetched and is reported as a Library gap ([ADR 0012](../adr/0012-scope-stablecoin-rules-plus-referenced-provisions.md)).

An Instrument that falls out of reach is **kept and marked out of scope**, never deleted, so past Answer records still trace.

## 10. Citability timeline

Answering **precomputes**, for every Deepest unit, when it can be cited: rows of `(Provision path, Version, citable period as a daterange, Legal status, cited-text source)`. The cited-text source is either the Consolidated text or, during Pending consolidation, the Amending instrument's provision.

- **Inputs:** the Provision's own Effective period or its Version's default, Contingent effective dates, Superseded Versions, Rejected Versions (the previous Version applies again), *withdrawn by* dates, Amendment targets and Pending consolidation. Drafts get no Legal status and are served only for the Proposals section.
- **Recalculation:** per Instrument and Generation, whenever an input changes (a Version is loaded, a rejection, a *withdrawn by* link, an Amendment target, or a Contingent effective date becoming fixed), **in the same transaction** as that change. Each recalculation first takes that Instrument's **lock row** exclusively. When an Amending instrument changes another Instrument's timeline, the lock rows are taken in a fixed order.
- **Contingent effective dates:** *not yet effective* up to the latest possible date, with the condition text carried on the Citation. The system never guesses an earlier date.
- **Calculation** is one pure domain function, `(Instrument history) → timeline`, unit-tested exhaustively against the hard cases (MiCA Art. 149, GENIUS Sec. 3(b), NYDFS Part 202 withdrawing the 2022 Industry Letter).

Rejected: resolving at query time in SQL. The rules would be spread across complex, hard-to-test queries.

## 11. Search and ranking

Search is local SQL in Answering, written by us behind the repository port. Spring AI's vector store abstraction is not used for retrieval, because the filters have to run inside each search ([ADR 0007](../adr/0007-own-orchestration-spring-ai-for-plumbing-only.md)). Three searches, merged with **reciprocal rank fusion (RRF)**, run separately and in parallel for each Jurisdiction (its Parent jurisdictions are searched as their own Jurisdictions):

1. **Vector search** over Passages, each embedded with its parent headings.
2. **Full-text search** with a text configuration that keeps legal tokens intact ("36(1)(a)", "§ 4"), plus a dictionary of defined terms built from each Instrument's definitions provision.
3. **Reference lookup:** a deterministic parser picks provision references out of the Question and looks up their Provision paths directly. These hits always rank first.

- The citability filter (§10), Generation, Jurisdiction and Authority label filters apply **inside each search**, never afterwards.
- **Vector search is exact** from stage 1. It compares the Question against every Passage that passes the filters, so it never misses one and gives the same result every time. Filtered approximate search can silently miss Passages, which here is a correctness risk. There are no partitions: the `generation_id` column with an ordinary index on Generation and Jurisdiction is enough at this size.
- **Trigger for HNSW:** `evaluationTest` records search time on every run. If exact search passes a set limit (initially 50 ms per Jurisdiction), add HNSW behind the repository port, and check its recall against exact search before relying on it.
- **Expansion with *interprets*:** each Provision hit brings along the Guidance that interprets it, marked as Guidance.
- k and the fusion weights are tuned by `evaluationTest`.
- **No model re-ranker in v1.**

## 12. Checking claims

1. **Structured drafting.** The model writes the Law section as structured output, `[{sentence, citations: [Provision path…]}]`. A sentence without a Citation is rejected.
2. **Deterministic gates** (code, no model). Each cited Provision path must have been in the retrieved set, must be a Deepest unit, must be citable on the As-of date (§10), and must not be a Draft.
3. **Isolated model check per sentence.** One call per sentence, with its own prompt. It sees only the sentence, the cited unit's text, and the Passage and headings labelled *context only, not evidence*. It returns `SUPPORTED`, `SUPPORTED_BY_SIBLING(path)` or `NOT_SUPPORTED`, with a reason. A sibling verdict moves the Citation and re-checks that sentence. Checks run in parallel, and the checker gets no drafting context.
4. **Regeneration.** If any sentence fails, the whole Law section is regenerated from the cited units, with the failure reasons as feedback. After N attempts (initially 3), only sentences still failing are dropped, and the Answer carries *"Part of this answer was removed because it could not be verified."* ([ADR 0006](../adr/0006-law-and-analysis-strictly-separated.md)).
5. **Verdict reuse within one run.** After a regeneration, a sentence is not sent to the checker again if an earlier attempt in the same Question run checked the same input. The key is the exact sentence text, its full list of Citations, the Fingerprints of the cited units and of the context Passage, the checker model and the prompt version. Nothing is reused across Questions or Tenants. Accepted cost: Claude is not perfectly repeatable even at temperature 0, so a fresh check would give a borderline sentence a second chance to be caught.
6. **Citability gate at write time.** A Version can be rejected during the 30 to 120 seconds a Question runs. As the last step, **in the same transaction as the Answer record `INSERT`**, Answering takes a shared lock on the lock row of every cited Instrument and on the active-Generation row, then confirms each cited unit is still citable on the As-of date. Every timeline recalculation (§10) and every Generation switch takes those rows exclusively, so a rejection, a newer Version, a *withdrawn by* link or a switch either lands first and is seen, or waits. If any is not, the run goes back to retrieval and starts over, at most twice, then ends as `failed` with the reason. A record can therefore never cite text that stopped being citable before the record was written.

**Every attempt and verdict is stored in the Answer record**, each verdict marked *checked* or *reused*.

## 13. Asking and answering

An Answer is produced **asynchronously**.

- `POST /questions` stores the Question and returns its id. A worker in Answering runs the pipeline.
- `GET /questions/{id}/events` streams **server-sent events** carrying **stage progress only, never unchecked text**. Stage events are rows; the instance holding a browser's stream reads new rows on a short interval and resumes from the last event id after a reconnect, so any instance can serve any stream.
- **Fan-out:** retrievals per Jurisdiction, the Proposals section beside the Law section, and the per-sentence checks all run side by side on virtual threads (plain executors; structured concurrency is still a preview feature in Java 25). A bounded database pool stops virtual threads exhausting connections.
- When the pipeline finishes, the **Answer record is written in one insert**, with the citability gate (§12). Nothing partial is written or shown.
- A **Clarifying question** ends the run in state `needs clarification`. The user's reply re-runs the same Question with the clarification added to its Assumptions.
- **States:** `asked → queued → running → needs clarification | answered | failed`.
- **Leases.** A worker claims a Question with `SKIP LOCKED`, records a lease with an expiry time and releases the lock. It renews the lease with a heartbeat. An expired lease is picked up by another worker, up to a set number of attempts (initially 3), after which the Question is `failed`. Each lease carries a token. The final transaction checks the worker still holds it, and `answer_record` allows one record per Question, so a stalled worker and its replacement cannot both write. Instances finish their runs before shutting down, because a restart repeats every model call.
- **Admission control.** A Question is not started unless the model rate limiter (§17) has room for its estimated tokens. Waiting Questions show *queued, waiting for capacity*, with their position.
- **Fair turns per Tenant** in stage 2, so one Tenant's burst delays its own Questions and not everyone else's.
- The queue stays in the database, not Kafka: a Question's state must change in the same transaction as its Answer record.

## 14. Answer record storage

- **Shape:** an `answer_record` row whose full content (Question, Assumptions, As-of date, all sections, verbatim cited Passages, check attempts and verdicts, model and version per role) is a canonical **JSONB document**, plus `answer_record_citation` rows (record id, Provision path, Version identity, Fingerprint) for lookups by Version. Both carry `tenant_id`.
- **Add-only, enforced by the database:** Answering's runtime role has only `INSERT` and `SELECT` on these tables, and a trigger rejects any `UPDATE` or `DELETE` from every role except the maintenance role used for Tenant deletion.
- **Tamper evidence:** each record stores a **record Fingerprint**, the SHA-256 of its canonical JSON.
- **Erasure:** `asker_reference (reference → user)` is a separate table the runtime role may delete from. Erasure deletes that row, and the record is untouched.
- **Tenant deletion:** a separate maintenance role, used only by an Operator command, deletes a Tenant's records as a whole, after writing a `tenant_deletion_log` row.

## 15. Token classification

- One **`TokenClassifier` per Jurisdiction** in Answering's domain: a pure function `Coin facts → classification + basis`.
- Each rule names the **Provision paths** it applies. These are checked against the Library at startup and in the test set.
- The result is an **Assumption** with origin "derived from your tenant profile" and its basis cited. The user can override it for that Question.
- **Borderline facts** give `uncertain`, never a guess. If the classification changes the Answer, a Clarifying question is asked (FR-10).
- Rule changes are reviewed code changes, and the test set covers every rule.

## 16. Embeddings

- A **self-hosted open-weights embedding model**, the same in every stage, behind an `EmbeddingPort` ([ADR 0021](../adr/0021-self-hosted-embedding-model.md)).
- **The ingester embeds Passages** and ships the vectors in the Version bundle, tagged with `(model, version)`. The embedding model is an **attribute of a Generation** (§7): Answering refuses a bundle whose model differs from its Generation's, and **embeds Questions** with the active Generation's model. During a model change both models are served until the switch.
- Two pools of the embedding server in stage 2: a small, always-warm one for Questions, and a batch one that scales with rebuilds.
- The model is chosen by `evaluationTest` retrieval scores over 2 or 3 candidates. Changing it means a full rebuild into a new Generation plus re-evaluation.

## 17. Model roles and the rate limiter

A `ChatModelPort` with **one method per role**. Configuration maps each role to a model, and the **checker is never weaker than the drafter**.

| Role | Stage 1 model (Anthropic API) | Why |
|---|---|---|
| Drafting (Law and Proposals sections) | Opus 5.5 | Quality of cited prose |
| Claim check (§12) | Opus 5.5 | The 100% supported-claims bar rests on it |
| Analysis | Opus 5.5 | Reasons about how Provisions interact |
| Helpers (extracting the jurisdiction and coin from the Question, deciding whether to ask a Clarifying question) | Haiku 5.5 | Small structured tasks |

- Every call uses temperature 0 and structured output. The Answer record stores the model id and version for each role.
- Changing a role's model is configuration, but it must pass `evaluationTest` first.
- Stage 2 maps the same roles to Bedrock model ids.
- **Rate limiter per role**, covering requests and tokens per minute. Claude's rate limit caps throughput, so more instances add no capacity. All instances share one budget per role, kept in Answering's database. A call reserves its estimated tokens before it is sent and corrects the figure afterwards. The limiter slows down when Claude answers "too many requests". A call waiting for budget holds no database connection.
- **Prompt caching** for the checker's repeated instructions is worth testing, not assumed: parallel calls all miss a cold cache, and a short prefix may be too small to cache.

## 18. Authentication

- **People log in to Answering only:** Spring Security, a session in an HTTP-only cookie, Argon2 password hashes, and sessions stored with Spring Session JDBC. Stage 2 adds OIDC login per Tenant on the same session model.
- **Operator accounts are separate:** a Reviewer is an `operator_user` in its own table and login realm, not a Tenant user ([ADR 0015](../adr/0015-library-review-is-operator-only.md)).
- **Between the deployables there are no calls to authenticate.** The ingester may only produce to the event topics and write bundles; Answering may consume the event topics, create and produce to its own `*.dlt` topics, and read bundles. Kafka access control and object storage permissions enforce this in stage 2, including Answering's permission to create `*.dlt` topics.
- Answering checks each bundle's Fingerprint against the event before loading it.

## 19. Evaluation scoring

`evaluationTest` scores every change against the Test set ([PRD §8](../PRD.md)). CI runs it as a merge gate on every pull request. A pull request that changes only documentation (`docs/`, `openspec/`, root Markdown and agent tooling), or only documentation and the web app (`web/`), cannot change an Answer, so CI reports the check as skipped (the web app rule decided by the owner, 2026-11-29, #51).

- **Mechanical metrics are scored in code:** each Citation's Provision path against the Approved answer's backing Provisions (the approved unit or an ancestor of it); citability on the As-of date and no Draft in the Law section, against the timeline; a Gap admitted wherever the Approved answer is a Gap.
- **Judgement metrics use a model judge:** correctness against the Approved answer, correctness on date questions, and meaning changed by a dropped sentence. The judge is its own role (Opus) with its own prompt, and gives a verdict on each key claim (`matches / contradicts / missing`).
- **The judge is calibrated:** the compliance team hand-grades about 30 answers, and the judge must agree on at least 95% of verdicts. The calibration set is re-run whenever the judge's prompt or model changes.
- **Report:** per metric and per question, compared against the previous run, with per-stage timings and search time (§11).

## 20. Archive and bundle storage

- **`ArchivePort` is write-once:** a Snapshot is written to a temporary location and renamed into place atomically. The adapter refuses to write to an existing Snapshot folder, and the port has no update or delete. The layout is as in [ADR 0001](../adr/0001-archive-is-source-of-truth.md).
- **Version bundles and rebuild manifests** (§3.3, §7) sit in the same object storage under a separate prefix. They are immutable too, but derived, so they may be pruned and regenerated.
- **Stage 1:** filesystem adapter, plus a scheduled sync to an **object storage bucket with versioning and object lock**. Stage 1 holds only public legal texts, so this doesn't conflict with [ADR 0011](../adr/0011-staged-hosting-and-data-restriction.md).
- **Stage 2:** object storage adapter writing directly to an S3 bucket with **Object Lock in compliance mode** for the Archive.
- **Integrity:** a nightly job recomputes a sample of Snapshot Fingerprints against `meta.json`, and the whole Archive weekly. Mismatches reach the Daily summary as events.

## 21. What is deliberately not in the design

- **No read replicas yet.** The Library is thousands of Passages. Add them only if a load test shows the database is a limit.
- **No autoscaling on queue depth.** Under a model rate limit, more instances add no throughput, and scaling in restarts runs.
- **No Redis and no separate vector database.** The Question queue, stage events, limiter and sessions fit in PostgreSQL at this scale.
- **No shared cache of Answers.** Every Answer is its own audit record, and reuse across Tenants would cross the tenancy line.
- **No streaming of unchecked text.**
- **No record partitioning yet.** Revisit when the table is large; add-only grants and triggers would have to cover every partition.

**Starting targets, to be replaced by the first load test** (nothing is measured yet): single-Jurisdiction Question p50 ≤ 20 s and p95 ≤ 45 s; three-Jurisdiction Comparison p95 ≤ 90 s; one Jurisdiction's search p95 ≤ 50 ms; full rebuild ≤ 1 hour with no effect on Answer latency. Throughput is set by the model rate limit: Questions per minute ≈ token rate limit ÷ tokens per Question.

---

## Naming (decided by the owner, 2026-11-28)

- Root Java package: `dev.stablecoin.agent`, with `dev.stablecoin.agent.ingester` and `dev.stablecoin.agent.answering` for the two deployables
- Error codes: `SCA-{AREA}-{NNNN}`, where the area is `ING` (ingester) or `ANS` (Answering)
