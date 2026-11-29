# Epics: Stage 1 (draft)

| | |
|---|---|
| **Status** | Agreed 2026-11-28. Every epic is a GitHub issue labelled `epic` (number in its heading). E1 (#1) has its full spec and tickets #2–#9; the others are outlines until `/to-spec` fills them in |
| **Source** | [PRD](../PRD.md) · [System design](../design/system-design.md) · [ADRs](../adr/) · [Glossary](../../CONTEXT.md) |
| **Flow** | Each epic becomes one GitHub issue labelled `epic` (via `/to-spec`), then `/to-tickets <epic#>` breaks it into sub-issues. See [`docs/agents/issue-tracker.md`](../agents/issue-tracker.md) |

**Target:** the Stage 1 exit criteria in PRD §10: EU and US Library live, Test set approved, and the quality bar in PRD §8.2 met, all running locally in Docker Compose.

**Out of scope for every epic here:**
- the "Designed for, not built in v1" items (checklists, change alerts, pinning, PDF export, Slack, SaaS)
- UK, UAE, HK and SG
- the Playwright fetcher
- Bedrock, S3 Object Lock and OIDC login
- fair turns per Tenant and the two embedding pools

`tenant_id` on tenant-scoped data is in from day one ([ADR 0010](../adr/0010-shared-library-tenant-scoped-user-data.md)).

**How slicing works:** epics are capabilities, and tickets inside them are vertical slices. There is no separate frontend epic: each epic includes its own web-app screens and API.

---

## Order and dependencies

```
E1 Walking skeleton
 ├─ E2 MiCA in the Library ── E3 Search the Library ── E4 Cited and checked Answer
 │                                                       ├─ E6 Evaluation harness and Test set
 │                                                       ├─ E7 Law over time (EU) ── E8 US federal and New York Library ── E11 Comparisons
 │                                                       ├─ E9 Library scope, Cross-references and Gaps
 │                                                       ├─ E10 Review, freshness and the Daily summary  (also needs E5)
 │                                                       ├─ E12 Profiles, Assumptions and Clarifying questions  (also needs E5)
 │                                                       └─ E14 Question queue and model capacity
 │                     E13 Rebuilds and Generations  (needs E2 and E10)
 └─ E5 Accounts, Roles and Tenancy  (parallel with E2–E4)
```

Start E6 straight after E4. It is the merge gate on every pull request, so the later epics are measured as they land.

---

## E1: Walking skeleton (#1)

**Goal:** a green build of both deployables, with one event travelling from the ingester's outbox to Answering's inbox.

**Covers:**
- Gradle Kotlin DSL multi-module build (`ingester`, `ingester-api`, `answering`, `answering-api`) with a version catalog, after confirming versions on Maven Central (PRD §9 "verify before building": Spring AI 2.1 with the Anthropic API and pgvector, pgvector 0.8.7 on PostgreSQL 19, namastack on Boot 4.2)
- Docker Compose with PostgreSQL + pgvector (one database per deployable), Kafka and the self-hosted embedding server
- Flyway, Spotless, ArchUnit rules for the hexagonal layout, and the four test source sets (`test`, `integration-test`, `business-test`, `evaluation-test`), with `evaluationTest` wired into CI as a merge gate even while it is empty
- the namastack outbox → Kafka → `event_inbox` path with `X-Event-Id` deduplication and a dead-letter topic, proved with one real event record from `ingester-api` (system design §3.1)
- `ErrorCodes` in each deployable and `GlobalExceptionHandler` in Answering only, because the ingester serves no API (ADR 0019, #4), and the React/TypeScript app shell

**Blocked by:** none.

**Done when:** `./gradlew build` passes locally and in CI, and the outbox → Kafka → inbox chain is proved by four checks:
- **Publishing:** `OutboxEventPublishingIT` (#5) shows an event reaching Kafka only when its transaction commits.
- **Wire format:** `SourceFetchFailedWireFormatIT` (#5) freezes the record the ingester sends as a committed fixture.
- **Inbox:** `SourceFetchFailedInboxIT` (#7) replays that fixture byte for byte and finds it recorded once in `event_inbox`, with a redelivery skipped.
- **Whole stack:** the Compose smoke check starts every service from empty volumes and finds each one healthy.

## E2: MiCA in the Library (#10)

**Goal:** MiCA is fetched from Cellar into the Archive, parsed to Deepest units, and loaded into Answering's Library as a Version, ready to search.

**Covers:**
- the Cellar `SourceFetcher` with the MiCA seed catalogue entry, and the write-once `ArchivePort` (filesystem adapter, layout as in ADR 0001)
- the `snapshot_processing` stages: Fingerprint check → parse → version → embed → write bundle → publish (system design §8)
- the Formex `Parser` to Provisions, Deepest units, Provision paths and Passages with parent headings, keeping each Provision's outgoing Cross-references as text for E9
- Version identity from the normalised legal-text Fingerprint plus the content Fingerprint (ADR 0020)
- embedding Passages through the `EmbeddingPort`
- the Version bundle and `library.version-parsed` (system design §3.3)
- Answering's database-driven loader: one transaction per Version, the bundle Fingerprint checked, a redelivered event skipped, and the Instrument parked on repeated failure
- a single Generation and the "not yet reviewed" status from day one, so E7, E10 and E13 extend rather than migrate

**Blocked by:** E1.

**Done when:** an integration test runs a recorded Cellar response through both deployables and finds MiCA Art. 36(1)(a) in Answering's Library with its Passage, headings and embedding, and running it twice loads it once.

## E3: Search the Library (#11)

**Goal:** given a query and a Jurisdiction, Answering returns the right Passages, and a person can open any Provision with its Passage highlighted.

**Covers:**
- hybrid search for one Jurisdiction behind the repository port: exact vector search, full-text search with a configuration that keeps legal tokens intact plus the defined-terms dictionary, and reference lookup ranked first, merged by RRF (system design §11)
- Generation and Jurisdiction filters inside each search, never afterwards
- embedding the query with the active Generation's model
- the source viewer in the web app and API: a Provision's text with the cited Passage highlighted (the target of FR-2's click-through)

**Not here:** the As-of date and Authority label filters (E7), *interprets* expansion (E9), the HNSW trigger (E6).

**Blocked by:** E2.

**Done when:** searches for "Art. 36(1)(a)", "reserve of assets" and a defined term each return the expected MiCA Passages first, and the viewer highlights them.

## E4: Cited and checked Answer (#12)

**Goal:** a Question about MiCA gets a Law section in which every sentence is cited to a Deepest unit and checked, and the Answer is stored as an Answer record.

**Covers:**
- the `ChatModelPort` drafting and claim-check roles (system design §17)
- structured Law-section drafting, the deterministic gates, isolated per-sentence checks with `SUPPORTED_BY_SIBLING`, regeneration up to N attempts, and the dropped-sentence notice (system design §12, steps 1–4)
- "Not directly addressed" Gap answers (FR-3, the in-Library part)
- `POST /questions`, a worker that runs the pipeline, and `GET` for the finished Answer
- the Answer record: canonical JSONB with verbatim cited Passages and every check attempt and verdict, the record Fingerprint, `answer_record_citation`, and add-only grants and trigger (FR-12, system design §14)
- web app: ask a Question, read the Answer, and click a Citation to open the source viewer from E3 (FR-2 basics)

**Not here:** effective dates and the As-of date (E7), review labels beyond "not yet reviewed" (E10), SSE and leases (E14). Runs as a seeded development Tenant and User until E5 lands.

**Blocked by:** E3.

**Done when:** a business test with a stubbed model shows that a sentence failing its check triggers regeneration, and that the Answer record holds the verbatim cited Passages and matches its Fingerprint. A manual run against the real model then answers a MiCA Article 36 Question correctly.

## E5: Accounts, Roles and Tenancy (#13)

**Goal:** people log in as Members, Admins or Reviewers, and tenant-scoped data is isolated by Tenant.

**Covers:**
- Stage 1 username and password login: Spring Security, HTTP-only session cookie, Argon2, Spring Session JDBC (FR-16, system design §18)
- a separate `operator_user` realm for Reviewers (ADR 0015)
- Member and Admin roles, and Admin user management (FR-15)
- the Asker reference table, Erasure, and Tenant deletion through the maintenance role with `tenant_deletion_log` (FR-12, system design §14)

**Blocked by:** E1.

**Done when:** a Member of Tenant A cannot see Tenant B's Questions or Answer records, and a Reviewer can log in only through the operator realm.

## E6: Evaluation harness and Test set (#14)

**Goal:** every pull request is scored against the Test set, and the scores are trustworthy.

**Covers:**
- Test set draft export and approved-file import, recording each Approved answer's backing Provisions and who approved it and when (PRD §8.1)
- mechanical metrics in code: backing Provisions, citability on the As-of date, no Draft in the Law section, Gaps admitted
- the model judge role with per-key-claim verdicts, and calibration against about 30 hand-graded answers at ≥95% agreement (system design §19)
- a per-metric, per-question report compared with the previous run, with per-stage timings and search time (the 50 ms HNSW trigger)
- embedding model selection across 2 or 3 candidates (system design §16)

**Blocked by:** E4. The Test set itself grows as E7, E8, E9 and E11 add date, US, Cross-reference and Comparison questions.

**Done when:** CI fails a pull request that lowers a §8.2 metric, and the judge passes calibration.

## E7: Law over time (EU) (#15)

**Goal:** every Answer is correct for its As-of date, including future dates, consolidated texts and Drafts.

**Covers:**
- Consolidated texts as Versions, with Amending instruments ingested as Instruments in their own right (ADR 0018)
- Amendment targets and Pending consolidation (PRD §7.3, steps 5–6)
- Effective periods, Default effective periods and Contingent effective dates read from commencement clauses (ADR 0004)
- Superseded Versions
- the Citability timeline as one pure function, recalculated in the same transaction under Instrument lock rows, and tested against MiCA Art. 149 (system design §10)
- the As-of date on Questions (FR-5) and the Future-date caveat
- the Proposals section, with Drafts never in the Law section, and *finalised by* links
- Citations showing the Authority label, Version, Effective period or Contingent effective date, and the consolidated-text "not authentic" note (FR-2)

**Blocked by:** E4.

**Done when:** a Question as of a date before 30 Jun 2024 does not cite MiCA Titles III/IV as effective, and a future-date Question lists Drafts only in the Proposals section.

## E8: US federal and New York Library (#16)

**Goal:** GENIUS, the federal implementing rules and the NYDFS texts are in the Library, with New York nested inside US federal.

**Covers:**
- `SourceFetcher`s for the Federal Register API, govinfo and the eCFR, and `Parser`s for USLM, Federal Register XML and eCFR XML (section → subsection → paragraph → subparagraph)
- nested Jurisdictions (`us`, `us/ny`), where choosing New York also searches US federal (ADR 0016)
- *withdrawn by* with dates (NYDFS Part 202 ending the 2022 Industry Letter) in the Citability timeline
- GENIUS Sec. 3(b) and its Contingent effective date
- the OCC final rule and Treasury's state-certification procedures rule
- the seed catalogue entries for US federal and New York

**Open question:** the docs name no Official source or fetcher for the NYDFS 2022 Industry Letter (a PDF on dfs.ny.gov), and PDF parsing is marked "later". Decide the channel (and whether the robots.txt and terms allow it) before this epic's spec.

**Blocked by:** E7.

**Done when:** a New York Question cites both NYDFS and GENIUS provisions with correct Legal status as of today and as of 19 Jan 2027.

## E9: Library scope, Cross-references and Gaps (#17)

**Goal:** the Library reaches exactly the provisions the stablecoin rules depend on, and Answers say plainly when something is outside it.

**Covers:**
- the full seed catalogue and the discovery queries per source (Cellar SPARQL, Federal Register searches, eCFR parts, EBA/ESMA Q&As), with newly discovered Instruments going live as not yet reviewed (system design §9)
- reference-driven discovery: Cross-references resolved to Provision paths, Referenced provisions fetched to depth 2, Act references storing only title, identifier and status, and Instruments kept but marked out of scope (ADR 0012)
- following Cross-references up to two steps while answering, and Library gaps ("depends on Regulation X Art. Y, which is not in the library") (FR-3, FR-11)
- Guidance and *interprets*: each Q&A is its own Instrument, and search brings the Guidance along with the Provision it interprets
- the Analysis section, always on Gaps, with the Admin toggle per user or per Role (FR-1, ADR 0006)
- Language standing on Citations (ADR 0013)

**Open question:** EBA/ESMA guidelines and Q&As are not in Cellar, and the docs name no fetcher for them. Decide the Official source before this epic's spec.

**Blocked by:** E4. Its US part waits for E8.

**Done when:** a MiCA Question that depends on the travel-rule regulation cites the Referenced provision, and a depth-3 dependency is reported as a Library gap.

## E10: Review, freshness and the Daily summary (#18)

**Goal:** bad updates are caught or reversible, stale sources are visible, and the Reviewer sees everything in one Daily summary.

**Covers:**
- Quality checks and Held back Snapshots with `snapshot.held-back` (PRD §7.3, step 3)
- Review status, review and reject, and the Review log, with Rejected Versions never cited and the previous Version applying again (FR-7, FR-13, ADR 0005)
- the citability gate at write time: a shared lock on the Instrument lock rows in the Answer record transaction, with retrieval retried at most twice (system design §12, step 6)
- `source.fetch-succeeded` and `source.fetch-failed`, Source freshness, Jurisdiction freshness, Stale marking on Answers, and freshness shown as degraded while an Instrument is parked (FR-6)
- the Daily summary: new and changed Versions, Held back Snapshots, failed fetches, parked Instruments, dead-lettered messages, overdue reviews, and records citing a since-Rejected Version (PRD §7.4)
- the scheduled Archive sync to a versioned, object-locked bucket, and the nightly and weekly integrity jobs (system design §20)
- the Reviewer screens in the web app

**Blocked by:** E4 and E5 (the Reviewer realm).

**Done when:** rejecting a Version mid-run makes the Question retry and cite the previous Version, and the Daily summary lists the earlier Answer records that cited it.

## E11: Comparisons (#19)

**Goal:** multi-Jurisdiction Questions get a side-by-side table with Citations in every cell.

**Covers:**
- retrieval per Jurisdiction on virtual threads with a bounded database pool, where Parent jurisdictions get their own column (FR-4, system design §13)
- the Comparison table in the Answer, the Answer record and the web app
- the 90 s p95 starting target for a three-Jurisdiction Comparison

**Blocked by:** E8.

**Done when:** "EU vs US reserve rules" returns separate EU, US federal and New York columns, with every cell cited and checked.

## E12: Profiles, Assumptions and Clarifying questions (#20)

**Goal:** vague Questions are filled in from Profiles, with every Assumption shown and editable.

**Covers:**
- the Tenant profile and User profile, Coins, Coin facts and Business activities, where the User profile only narrows (FR-8)
- a `TokenClassifier` per Jurisdiction, with rule Provision paths checked at startup and `uncertain` on borderline facts (ADR 0017, system design §15)
- Assumptions with their origin, a one-click edit for one Question, and the Question overriding both Profiles (FR-9)
- the helper model role, Clarifying questions, and the `needs clarification` state (FR-10)

**Blocked by:** E4 and E5. Token classification for the US waits for E8.

**Done when:** a Question without a Jurisdiction gets "Assuming: EU (your profile), EUR coin issuer (tenant profile)", and changing that Assumption changes the Answer.

## E13: Rebuilds and Generations (#21)

**Goal:** the whole Library can be rebuilt from the Archive after a parser change, reviewed as a diff, and switched or rolled back.

**Covers:**
- `library.rebuild-started`, `-completed` and `-abandoned`, with tagged Version events loaded into a new Generation and daily events loaded into every held Generation (system design §7)
- the Rebuild manifest, the Rebuild diff, the Reviewer switch in one transaction, and rollback
- the embedding cache keyed by Passage text Fingerprint and model
- reviews kept through rebuilds by Version identity, and resets listed as "re-parsed, review reset"
- the one-hour full-rebuild starting target, with no effect on Answer latency

**Blocked by:** E2 and E10 (review state).

**Done when:** a parser change rebuilt from the Archive produces a diff a Reviewer can approve, and rolling back restores the previous Generation.

## E14: Question queue and model capacity (#22)

**Goal:** Questions run reliably under the model rate limit, with progress shown and no lost or duplicated runs. All items are Stage 1 unless marked.

**Covers:**
- `GET /questions/{id}/events` SSE with stage progress only, resumable from the last event id (system design §13)
- leases with heartbeat, expiry and a token checked in the final transaction, a maximum number of attempts, and graceful shutdown
- the per-role rate limiter in Answering's database, covering requests and tokens per minute, with reservation and correction and backing off on 429 responses (system design §17)
- admission control, and the "queued, waiting for capacity" position
- verdict reuse within one run (system design §12, step 5)
- the single-Jurisdiction p50 ≤ 20 s and p95 ≤ 45 s starting targets, checked by a first load test
- *Stage 2, listed only:* fair turns per Tenant

**Blocked by:** E4.

**Done when:** killing a worker mid-run lets another finish the Question with exactly one Answer record, and a burst of Questions queues instead of hitting 429 responses.

---

## Coverage check

| Requirement | Epic |
|---|---|
| FR-1 Answer sections: Law section | E4 |
| FR-1 Proposals section | E7 |
| FR-1 Analysis section and toggle | E9 |
| FR-2 Citation precision and click-through | E3 (viewer), E4 (Citations), with labels added in E7 (dates, consolidated), E9 (language standing) and E10 (review status) |
| FR-3 Gaps: Not directly addressed | E4 |
| FR-3 Library gaps | E9 |
| FR-4 Comparisons | E11 |
| FR-5 Point in time | E7 |
| FR-6 Freshness | E10 |
| FR-7 Unreviewed label | E2 (status), E4 (label on Citations), E10 (review flow) |
| FR-8, FR-9, FR-10 Profiles, Assumptions, Clarifying questions | E12 |
| FR-11 Cross-references | E9 |
| FR-12 Answer record | E4, with Erasure and Tenant deletion in E5 |
| FR-13 Review log and rejection | E10 |
| FR-14 Reproducibility | E4 (verbatim Passages), proved in E13 |
| FR-15, FR-16 Roles and login | E5 |
| PRD §7.3 steps 1, 2, 4, 8 | E2 |
| PRD §7.3 step 7 Index | E2 (embeddings), E3 (search) |
| PRD §7.3 step 3 Quality checks | E10 |
| PRD §7.3 steps 5–6 Versions and Amendment targets | E7 |
| PRD §7.4 Monitoring | E10 |
| PRD §8 Quality bar and Test set | E6 |
| PRD §9 version checks | E1 |
| System design §3 Events | E1 (transport), E2 (version-parsed), E10 (source and held-back), E13 (rebuild) |
| §5 Modules · §6 Version identity | E1 · E2 |
| §7 Generations | E13 |
| §8 Pipeline | E2 |
| §9 Instruments in scope | E2 (MiCA seed), E8 (US seeds), E9 (discovery) |
| §10 Citability timeline | E7, with *withdrawn by* in E8 |
| §11 Search | E3, with *interprets* in E9 and the HNSW trigger in E6 |
| §12 Claim checking | E4 (steps 1–4), E14 (step 5), E10 (step 6) |
| §13 Asking and answering | E4 (basic), E14 (SSE, leases, admission), E11 (fan-out) |
| §14 Answer record storage | E4, E5 |
| §15 Token classification | E12 |
| §16 Embeddings | E1 (server), E2 (Passages), E3 (queries), E6 (model choice) |
| §17 Model roles and rate limiter | E4 (roles), E14 (limiter), E12 (helper role), E6 (judge role) |
| §18 Authentication | E5 |
| §19 Evaluation | E6 |
| §20 Archive storage | E2 (ArchivePort), E10 (sync, integrity) |
