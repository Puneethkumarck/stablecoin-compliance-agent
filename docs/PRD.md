# PRD: Stablecoin Regulation Compliance Agent

| | |
|---|---|
| **Status** | Draft v1.2: decisions agreed in the design session of 2026-11-27, refined in the domain-modeling and system-design sessions of the same day |
| **Owner** | Puneeth |
| **Related** | [Regulatory landscape research](research/stablecoin-regulatory-landscape.md) · [Domain glossary](../CONTEXT.md) · [ADRs](adr/) · [System design](design/system-design.md) |

---

## 1. Summary

An AI agent that answers questions about stablecoin regulation across jurisdictions, using only official sources. Every legal statement is cited down to the exact provision (for example *MiCA Art. 36(1)(a)*) and tied to the version of the text effective on the relevant date. Terms in this document are used as defined in the [domain glossary](../CONTEXT.md).

It is used inside stablecoin fintech companies by compliance officers and other team members. It starts as an internal tool and is designed to become a multi-tenant SaaS product later.

## 2. Problem

Stablecoin rules are spread across many jurisdictions, regulators and document types: laws, technical standards, guidelines, Q&As and drafts. They change often. Compliance teams today:
- search regulator websites and PDFs by hand
- rely on secondary commentary that may be out of date
- struggle to compare rules across countries
- can't easily show an auditor *which version* of a rule a past decision relied on

General-purpose AI tools are not acceptable here. They can't be trusted on citations, they don't know whether a text is in force, a draft or superseded, and they fill gaps with plausible-sounding law.

## 3. Users and roles

A **User** is any person who can log in. Each User holds one tenant role. Reviewer is a separate role that acts for the operator.

| Role | Kind | Who | Can do |
|---|---|---|---|
| **Member** | Tenant role | Compliance officers, legal, product and other team members of a tenant | Ask questions, view answers and sources, manage own user profile |
| **Admin** | Tenant role | A tenant's administrator | Everything a Member can, plus manage users, the tenant profile and settings (e.g. analysis section on/off) |
| **Reviewer** | Operator role | Senior compliance staff acting for the operator | Review or reject versions in the shared library, and approve test-set answers. A review counts for every tenant, and no tenant role can review ([ADR 0015](adr/0015-library-review-is-operator-only.md)) |

## 4. Goals and non-goals

### Goals (v1)
1. Answer **direct questions** about stablecoin regulation with provision-level citations.
2. Produce **side-by-side comparisons** across jurisdictions, e.g. reserve rules in the EU vs US.
3. Never present an unsupported legal claim as law; say clearly when the sources don't address a question.
4. Know **when** each provision applies: not yet effective (including contingent dates), effective, or no longer effective. Drafts are never law and are always shown as *"proposed, not in force"*. Answer "as of" any date.
5. Keep a permanent, reproducible **record of every answer** for audit.

### Designed for, not built in v1
- **Obligation checklists and gap analysis** ("we want to issue a USD coin in the UAE; what applies?")
- **Change alerts** to users ("what changed this month that affects us?")
- **Pinning** answers to decisions and **PDF export**
- **Slack** interface
- **Multi-tenant SaaS** and tenant login (single sign-on)

### Non-goals
- Legal advice. The tool is a research aid; the analysis section is always labeled as non-authoritative.
- Full AML/CFT, sanctions, consumer-protection or general crypto-asset coverage.
- Law-firm or industry commentary.
- Languages other than English.

## 5. Scope

### Jurisdictions (in order)
| Phase | Jurisdictions | Status today (see research file) |
|---|---|---|
| v1 | **EU** (MiCA Titles III/IV plus EBA/ESMA standards, guidelines and Q&As) | Entered into force 29 Jun 2023; Titles III/IV apply from 30 Jun 2024 |
| v1 | **US (federal)** (GENIUS Act plus federal implementing rules) | GENIUS effective by 18 Jan 2027 at the latest (contingent: earlier if 120 days pass after the final implementing rules). The OCC final rule and Treasury's state-certification procedures rule (effective 30 Sep 2026) are final; the others are proposed |
| v1 | **New York**, inside US (NYDFS) | 2022 Industry Letter is effective; 23 NYCRR Part 202 is proposed and tied to the GENIUS effective date |
| Later (first) | **UK** (FSMA Cryptoassets Regulations 2026, FCA rules, BoE systemic regime) | Made; full regime applies from 25 Oct 2027. Rule text from legislation.gov.uk and the FCA Handbook, because FCA policy-statement PDFs are encrypted |
| Later | **UAE** (VARA, ADGM FSRA, DIFC DFSA, CBUAE) | Effective; sources partly block automation. How these split into nested jurisdictions must be settled before adding them |
| Later | **Hong Kong** (Stablecoins Ordinance, HKMA) | Effective since 1 Aug 2025 |
| Later | **Singapore** (MAS) | Draft; consultation closed Oct 2026 |

Jurisdictions are set where the rules actually differ, and they **nest**. Choosing a jurisdiction also brings in its parent jurisdictions (New York brings in US federal law). Comparisons give each nested jurisdiction its own column ([ADR 0016](adr/0016-nested-jurisdictions.md)).

### Law covered
- Stablecoin-specific rules.
- **Plus only the specific provisions** of other laws that those rules explicitly reference (e.g. the provisions of the EU travel rule regulation referenced by MiCA), not whole laws. This reaches **up to two cross-reference steps**, the same depth the agent follows when answering. A reference to a whole act brings in only that act's title, identifier and status, not its text ([ADR 0012](adr/0012-scope-stablecoin-rules-plus-referenced-provisions.md)).

### Source types and authority labels
Every instrument carries exactly one authority label. The label never changes over the instrument's life and is shown next to every citation:

| Label | Examples |
|---|---|
| **Law** | Regulations, statutes, ordinances |
| **Binding rule** | Technical standards (RTS/ITS), final agency rules, rulebooks |
| **Guidance** | Guidelines, official Q&As (each Q&A is its own instrument, linked to the provision it interprets), FAQs |
| **Draft** | Proposed rules, consultation papers and final draft RTS not yet adopted, always shown as *"proposed, not in force"* |

A proposal and the final rule that adopts it are **separate instruments**, linked by *finalised by*. An instrument that ends another is linked to it by *withdrawn by*, with a date (for example NYDFS Part 202 ending the 2022 Industry Letter). "Superseded" means only a later version of the same instrument ([ADR 0003](adr/0003-primary-sources-only-with-authority-labels.md)).

Commentary and secondary sources are excluded. A **licensed mirror** that republishes an official source's text word for word, with no editorial content, may stand in for a blocked official source ([ADR 0002](adr/0002-official-machine-channels-only.md)).

### Language
English only. Only **official English versions** are quoted, and their legal standing is labeled (e.g. *"official translation; Arabic text prevails"*). Machine translation, clearly labeled, is added only if a jurisdiction without an official English version becomes a real gap.

## 6. Functional requirements

### 6.1 Answers
- **FR-1 Answer sections.** Every answer has:
  - **"What the law says"** (law section): every sentence carries a citation and is checked against the **deepest unit it cites**. The surrounding paragraph is context only. It cites only adopted instruments, never drafts.
  - **"Proposed, not in force"** (proposals section): optional. It lists relevant drafts with their own citations.
  - **"Analysis (not legal advice)"** (analysis section): optional interpretation, clearly labeled, that states its uncertainty. It appears on any answer where it adds something and always on gaps. An Admin can switch it off per user or per role, and that setting wins ([ADR 0006](adr/0006-law-and-analysis-strictly-separated.md)).
- **FR-2 Citation precision.** Citations go down to the deepest unit the text has, such as Art. 36(1)(a) or § 4(a)(1)(A). Each citation shows the authority label, the version, the cited provision's effective period (or contingent effective date with its condition) and its review status. A citation to a consolidated text notes that it is not authentic and names the authentic source. A citation that comes through a licensed mirror says *"via licensed mirror of [official source]"*. Clicking it opens the source text with the passage highlighted.
- **FR-3 Gaps.** If the sources don't directly answer, the agent says *"Not directly addressed"* and shows the closest relevant provisions. If an answer depends on a provision outside the library, it says so explicitly (*"depends on Regulation X Art. Y, which is not in the library"*).
- **FR-4 Comparisons.** For multi-jurisdiction questions, the agent retrieves separately for each jurisdiction, nested jurisdictions included, and presents a side-by-side table with citations in every cell. "EU vs US" gives separate columns for US federal and New York.
- **FR-5 Point in time.** Answers are *"as of today"* by default. Users can pick any past or future date and get the text that applied (or will apply) on that date. For a future date, the law section uses only adopted texts, relevant drafts appear in the proposals section, and the answer carries the fixed caveat *"Based on texts adopted as of [today]; later changes are not known."* Provisions with contingent effective dates are shown as *"not yet effective; expected by [date] unless [condition] occurs earlier"*.
- **FR-6 Freshness shown.** Freshness is tracked per official source. For each jurisdiction involved, every answer shows the **oldest** last-successful-fetch time among the sources it used (*"US-federal sources as of [date]"*), with a per-source breakdown on click. Sources overdue against their expected fetch frequency are marked *stale*.
- **FR-7 Unreviewed sources.** Citations to versions not yet reviewed show *"not yet reviewed (added [date])"*. The label stays until a Reviewer acts and never expires with time. Rejected versions are never cited.

### 6.2 Context and ambiguity
- **FR-8 Profiles.**
  - **Tenant profile:** each tenant has one. It holds default jurisdictions and the tenant's **coins**, which may be its own or third-party coins it deals in (e.g. USDC held in custody).
  - **Coin facts:** each coin is described by law-neutral facts (reference currency or basket, what backs it, whether it is algorithmic) and by the business activities the tenant performs for it (issuer, custodian, exchange…).
  - **Token classification:** the coin's category in each jurisdiction (EMT/ART, payment stablecoin, FRVA, FRT…) is worked out from the coin facts, never entered by hand ([ADR 0017](adr/0017-coin-facts-not-token-types.md)).
  - **User profile:** each user may have one. It can narrow the tenant's coins and activities but never add to them, and it may set any default jurisdictions.
- **FR-9 Stated assumptions.** The agent fills missing context from the profiles and shows its assumptions at the top of the answer with their origin (*"Assuming: EU (your profile), EUR coin issuer (tenant profile)"*). Assumptions can be edited with one click, and an edit applies to that question only. Anything stated in the question overrides both profiles, and derived token classifications appear as assumptions so they can be corrected.
- **FR-10 Clarify when it matters.** If a missing detail would change the answer and the profile can't supply it, the agent asks one short clarifying question.

### 6.3 Cross-references
- **FR-11** Each provision stores its outgoing references. While answering, the agent follows references **up to two steps**, and ingestion covers the same depth. Anything beyond that is reported as a library gap.

### 6.4 Records and audit
- **FR-12 Answer record.** Every answer is stored permanently and cannot be edited later. Each record holds:
  - the question, a pseudonymous asker reference (not a name or email), and when it was asked
  - the stated assumptions
  - the "as of" date
  - the full answer (every section shown)
  - a **verbatim copy** of each cited passage, with its provision path, version ID, snapshot fingerprint and review status
  - the model and version used for each model role (drafting, claim check, analysis, helpers)
  - every claim-check attempt and its verdicts, including regenerations, with each verdict marked checked or reused
  - a record **Fingerprint** (hash of its content), so anyone can show it hasn't changed

  Records are never edited. **Erasure** of a person cuts the link from the asker reference to that person, and the record stays for audit. A tenant's records are deleted only as a whole, at the tenant's request and once retention allows, and that deletion is itself logged ([ADR 0009](adr/0009-answer-records-are-immutable.md)).
- **FR-13 Review log and rejection.** Every review or rejection of a version records who, when, and, for a rejection, why. A Reviewer can **reject** a live version. It then can't be cited and the previous version applies again. Answer records that already cited it stay unchanged and are listed in the daily summary ([ADR 0005](adr/0005-unreviewed-versions-go-live-immediately.md)).
- **FR-14 Reproducibility.** Any past answer's cited text can be shown exactly as it was, even after the law changes or the library is rebuilt from the archive, because the record holds the text itself.

### 6.5 Access
- **FR-15** Roles: Member and Admin (tenant roles) and Reviewer (operator role) (section 3).
- **FR-16** Simple username and password login in stage 1 (confirmed by the owner, 2026-11-28). Designed for tenant login (single sign-on) in stage 2.

## 7. Source collection and updates

### 7.1 Principles
- **Fully automated.** No manual uploads.
- **Local archive is the source of truth.** Every **snapshot**, meaning the exact bytes fetched, is saved into a permanent local archive. The database and search index can always be **rebuilt from the archive**, for example after improving the parser, without downloading anything again.
- **Official channels first.** Use official APIs and bulk services before anything else. In v1 these are:
  - EU Cellar (SPARQL and full-text endpoint), instead of eur-lex.europa.eu, which blocks scripts
  - the Federal Register API
  - govinfo.gov, instead of congress.gov, which blocks scripts
- **Respect site rules.** A browser-based fetcher (e.g. Playwright) is used only for sites whose robots.txt and terms of use allow automated access. The decision for each site is recorded in code. Sites that don't allow it are shown as **"not covered"**. For important ones, the fallback is a registered **licensed mirror**: a word-for-word republication of the official text with no editorial content, which citations name as such.

### 7.2 Archive layout
```
sources/archive/<jurisdiction-path>/<instrument-type>/<official-identifier>/<fetch-timestamp>/
  original.<ext>     exact bytes as downloaded
  meta.json          source URL, fetch time, content fingerprint, jurisdiction,
                     adopting body, regulator, authority label,
                     how it was obtained (API / bulk / licensed mirror / browser)
```
The jurisdiction path follows the nesting (`eu`, `us`, `us/ny`). Each folder is one snapshot, written once and never changed. Versions are worked out from snapshots during processing, never at fetch time ([ADR 0001](adr/0001-archive-is-source-of-truth.md)).

### 7.3 Pipeline (same for every source)
1. **Fetch**, daily or more often, into the archive.
2. **Fingerprint check**: skip unchanged files.
3. **Automatic quality checks**: article numbering holds together, dates are present, the source address is a known official source or a registered licensed mirror, and the authority label is consistent (e.g. a consultation can't be labeled Binding rule). Anything that fails is held back and reported.
4. **Parse into structure**: Title → Chapter → Article → paragraph → point (EU), and section → subsection → paragraph → subparagraph (US). Each piece keeps its parent headings and outgoing references, and commencement or application clauses are read for effective dates.
5. **Version**: create a new version only when the legal text has changed, and mark the previous version superseded. Where an instrument has been amended, versions are the official **consolidated texts** (Cellar for the EU, the eCFR for the US). Each version records the amending instruments behind it, and those are ingested as instruments in their own right ([ADR 0018](adr/0018-consolidated-texts-as-versions.md)). Each provision gets an effective period, by default the version's own, unless the text gives it its own dates. Effective dates may be **contingent**: the condition text plus the latest possible date ([ADR 0004](adr/0004-full-version-history-with-effective-dates.md)).
6. **Amendment targets**: for each amending instrument, record which provisions it changes. While a target's change is in effect but no consolidated text includes it yet (*pending consolidation*), citations point at the amending provision, not the outdated consolidated text.
7. **Index**: add to search at **paragraph level** with the article heading attached; citations resolve to the deepest unit.
8. **Go live immediately** with the *"not yet reviewed"* label.

### 7.4 Monitoring
- **Daily summary** to Reviewers: new and changed versions, held-back snapshots, failed fetchers, instruments whose events failed to load, answer records that cited a since-rejected version, and versions still not yet reviewed after a set age (e.g. 14 days). This is the groundwork for user-facing change alerts later.
- **Health check per fetcher**: a failed fetch or a changed page layout appears in the daily summary, so no jurisdiction goes stale without anyone noticing. Stale sources are also marked on the answers that rely on them.

## 8. Quality bar

### 8.1 Test set
- About **150 questions** across the EU and US, drafted from the sources and **approved or corrected by the compliance team**. Each approved answer records which provision backs each key claim, and who approved it and when.
- In stage 1, approval happens outside the system: the draft is exported to a file, and the approved file is imported back.
- Covers direct questions, comparisons, questions the sources don't answer, questions about specific dates (including the not-yet-effective GENIUS rules, contingent dates and future dates with drafts pending), and questions that follow cross-references. At least one question cites Treasury's state-certification procedures rule.
- Run automatically on every change to the system. Mechanical metrics (citations against the approved backing provisions, citability on the as-of date, no draft in the law section, gaps admitted) are scored in code. Correctness against the approved answer is scored per key claim by a separate model judge, which must agree with the compliance team's hand grades on at least 95% of a calibration set of about 30 answers before its scores count ([system design](design/system-design.md) §19).

### 8.2 Required before daily team use (stage 2 gate)
| Metric | Bar | How it's enforced |
|---|---|---|
| Legal claims supported by their citation | **100%** | Each law-section sentence is checked against the deepest unit it cites before display. If any sentence fails, the law section is regenerated; a sentence is dropped only after a fixed number of failed attempts, with a notice in the answer. Scored independently against the approved answers' backing provisions, and counting any meaning changed by a dropped sentence |
| Gaps admitted (no invented law) | **100%** | Gap rule (FR-3) plus test cases |
| Answers correct vs. the approved answer | **≥ 90%** | Test-set score |
| No citation to a version or provision not effective on the as-of date | **100%** | Test-set check |
| No draft cited in the law section | **100%** | Test-set check |
| Date questions correct vs. the approved answer | **≥ 90%** | Test-set score |

## 9. Technical approach

| Area | Choice |
|---|---|
| Backend | Java 25 (LTS), Spring Boot 4.2 |
| AI integration | **Spring AI** for the model connection and vector search only. Retrieval for each jurisdiction, date and authority filtering, sentence-by-sentence checking, gap handling and following references are **our own explicit code** |
| Model | Claude: **Anthropic API** in stage 1, **through the operator's cloud account** (Bedrock on AWS) in stage 2. The model sits behind a small interface so the switch is a configuration change |
| Deployables | Two: the **ingester** (fetching, parsing, rebuilds; publishes events, serves no API) and **Answering** (holds the Library, review, public API, login, answers, records, profiles), each with its own database ([ADR 0019](adr/0019-two-deployables-ingester-and-answering.md)) |
| Messaging | Kafka, with the namastack transactional outbox on the ingester. Each event points to a Version bundle in object storage ([ADR 0022](adr/0022-events-over-kafka-with-version-bundles.md)) |
| Storage | PostgreSQL with **pgvector** (meaning-based search, exact at first) plus PostgreSQL full-text (keyword search) for hybrid retrieval, in Answering's database |
| Embeddings | Self-hosted open-weights model, the same in every stage ([ADR 0021](adr/0021-self-hosted-embedding-model.md)) |
| Parsing | Java XML tooling for EU and US structured sources; Apache Tika / PDFBox for PDFs |
| Browser fetching (later phase) | Playwright, only where allowed |
| Frontend | React (TypeScript), talking to the backend API |
| Local runtime | Docker Compose |

**Design rules**
- The backend is API-first. The web app, a future Slack bot and the SaaS version use the same engine, through Answering as the single public entry point.
- Shared regulation library, with tenant-scoped user data (questions, answer records, profiles) from day one. Tenant uploads are not a v1 concept.
- Storage, model, auth and the file archive sit behind interfaces so stage 2 is configuration plus deployment, not a rewrite.

### Versions (checked 2026-11-27; confirmed on Maven Central, the Gradle Plugin Portal, npm and Docker Hub on 2026-11-28 for #2)

**Changed** marks a version or note that differs from the 2026-11-27 table.

| Component | Version | Notes |
|---|---|---|
| Java | **JDK 25** (current LTS) | JDK 27 is the newest feature release but is non-LTS; stay on LTS. The build sets a Java 25 toolchain and a Java 25 Gradle daemon |
| Gradle | **9.9.3** | Pinned through the wrapper. Supports Java 25 to 27 |
| Spring Boot | **4.2.0** (released 2026-11-19) | Use `RestClient`; `RestTemplate` is deprecated in 4.2. Boot-managed versions in use: JUnit Jupiter 6.1.3, AssertJ 3.27.7, Mockito 5.24.0, Awaitility 4.3.0, Lombok 1.18.48, Testcontainers 2.0.5, Flyway 12.11.0, Spring Kafka 4.2.0, Kafka client 4.4.0 |
| Spring AI | **2.1.0** (released 2026-11-20) | Built for Spring Boot 4.2. **Checked:** the Anthropic and pgvector starters resolve and start on Boot 4.2.0 against PostgreSQL 19 with pgvector 0.8.7. The chat model and the pgvector store were created, and `vector_store` was initialised. This was a throwaway check, not kept as a dependency (E4 adds Spring AI). Bedrock is checked in Stage 2 |
| Anthropic Java SDK | **3.8.0** (**changed**) | The version Spring AI 2.1.0 manages (`anthropic-java-core`). 3.14.0 is the latest release, but we pin to what Spring AI manages, as before |
| PostgreSQL | **19** (19.0) | **Checked:** `pgvector/pgvector:0.8.7-pg19` runs `CREATE EXTENSION vector` (version 0.8.7), HNSW and IVFFlat indexes, and an ordered `<=>` query. No fallback to 18 is needed |
| pgvector | **0.8.7** | Minimum version: fixes an IVFFlat security issue (CVE-2026-103484). Image `pgvector/pgvector:0.8.7-pg19` |
| Kafka (local and tests) | **4.4.0** | Image `apache/kafka:4.4.0`, single-node KRaft, in Compose and Testcontainers. Matches the Boot-managed Kafka client. Confirmed on Docker Hub (amd64 and arm64) for #3, 2026-11-28 |
| Embedding server | **TEI `cpu-1.10.0`** (placeholder until E6) | Image `ghcr.io/huggingface/text-embeddings-inference:cpu-1.10.0`, the latest stable CPU tag on ghcr.io, 2026-11-28. amd64 only; runs under Rosetta in OrbStack on Apple Silicon. Confirmed for #3 by starting it and embedding one text |
| Embedding model | **`BAAI/bge-small-en-v1.5`**, revision `5c38ec7c405ec4b44b94cc5a9bb96e735b38267a` (placeholder until E6) | 384 dimensions. Revision from the Hugging Face model API, 2026-11-28. E6 chooses the real model ([ADR 0021](adr/0021-self-hosted-embedding-model.md)) |
| Deployable base images | **`eclipse-temurin:25-jdk`** (build) / **`eclipse-temurin:25-jre`** (run) | Confirmed on Docker Hub (amd64 and arm64) for #3, 2026-11-28. The JRE image has no `curl`, so the Dockerfile installs it for the health check |
| Testcontainers artifacts | **2.0.5** (Boot-managed) | `org.testcontainers:testcontainers-postgresql` and `testcontainers-kafka`, from `testcontainers-bom-2.0.5` on Maven Central, 2026-11-28. `testcontainers-junit-jupiter` is not used. #6 adds `testcontainers-toxiproxy` (same BOM), which brings `eu.rekawek.toxiproxy:toxiproxy-java` 2.1.11 |
| Toxiproxy (tests only) | **2.13.0** (new) | Image `ghcr.io/shopify/toxiproxy:2.13.0`, the latest release tag on ghcr.io, with amd64 and arm64 images, checked 2026-11-29 for #6. It sits in front of a dedicated test broker so outage tests can cut Kafka off without changing its address. It isn't in Compose |
| namastack outbox | **2.0.0** (released 2026-11-20, checked 2026-11-29 for #5; new, was "left to #5") | `io.namastack:namastack-outbox-starter-jdbc`, with our own Kafka handler (`namastack-outbox-kafka` is not used). **Checked** in the 2.0.0 jars: (1) **Boot 4.2:** its Gradle module metadata builds against `spring-boot-dependencies` 4.2.0, and it uses Jackson 3 (`tools.jackson`). (2) **Retrying without a limit:** there is no no-limit setting. A record gives up only when `failureCount > maxRetries`, and `namastack.outbox.retry.max-retries` takes any positive `int` with no upper bound, so `2147483647` (`Integer.MAX_VALUE`) is never exceeded. #6 sets it, with a 60 s backoff cap, and proves it through a Kafka outage. (3) **Later records with the same key wait behind a failing one:** `namastack.outbox.processing.stop-on-first-failure` defaults to `true`, and the poll query takes a key's record only when no earlier uncompleted record with that key exists. Kafka values use Spring Kafka's `JacksonJsonSerializer` (Boot-managed), built from Boot's `JsonMapper` |
| io.spring.dependency-management | **1.1.7** | Gradle plugin |
| Spotless / palantir-java-format | **8.12.0** / **2.103.0** | Formatting gate in `check` |
| JaCoCo | **0.8.16** | Coverage gate in `check`; reads Java 27 class files |
| foojay toolchain resolver | **1.0.0** | Provisions JDK 25 when it isn't installed locally |
| ArchUnit | **1.5.1** (`archunit-junit6`) | **Changed:** use the JUnit 6 artifact, because Boot 4.2 manages JUnit 6.1.3 and `archunit-junit5` is built on JUnit Platform 1.14 |
| MapStruct | **1.6.3** | Latest stable; 1.7.0 is still beta |
| WireMock (standalone) | **3.13.2** | Latest stable; 4.0.0 is still beta. Check against Boot 4.2 when first used |
| Apache Tika | **4.2.0** | Not checked yet: confirmed by E2, the first epic that parses. 3.3.x is still supported if 4.x causes problems |
| Apache PDFBox | **3.0.8** | Not checked yet: confirmed by E2 |
| Playwright (Java) | **latest 1.65.x** | Later phase only; confirmed when that phase starts |
| React | **19.3.1** | npm, checked 2026-11-29 for #9. Pinned exactly in `web/package.json` with `react-dom` 19.3.1 |
| TypeScript | **6.0.3** (**changed**: decided by #9) | 7.0.2 (the Go compiler) is the npm latest, but `typescript-eslint` 8.74.0, the newest, supports only `typescript <6.1.0`, so the project uses 6.0.3, the newest 6.0. Revisit when `typescript-eslint` supports 7. Checked 2026-11-29 |
| Node | **26.13.1** (new) | Newest LTS (Lithium), checked 2026-11-29 for #9. Pinned in `web/.nvmrc`; image `node:26.13.1-alpine` builds the web app. `eslint` 10 and `vitest` 5 need Node 22.12+ or 24+/26+ |
| Frontend tooling | **Vite 8.4.0**, `@vitejs/plugin-react` 6.3.0, **ESLint 10.16.0**, `@eslint/js` 10.0.1, `typescript-eslint` 8.74.0, `eslint-plugin-react-hooks` 7.1.1, `globals` 17.14.0, **Vitest 5.1.2**, jsdom 31.0.1, `@testing-library/react` 16.3.3, `@testing-library/dom` 10.4.2, `@types/react` 19.3.3, `@types/react-dom` 19.3.0, `@types/node` 26.6.11 (new) | npm, latest stable releases, checked 2026-11-29 for #9. All pinned exactly with a committed lockfile |
| nginx (local web server) | **1.30.8** (new) | Image `nginx:1.30.8-alpine`, the current stable line on Docker Hub, checked 2026-11-29 for #9. Serves the web app and forwards `/answering/` to Answering |

**Checks before building (done for #2, 2026-11-28):**
- pgvector 0.8.7 supports PostgreSQL 19, so the project uses PostgreSQL 19.
- Spring AI 2.1 resolves and starts with the Anthropic API and pgvector starters on Spring Boot 4.2. The Bedrock check is left to Stage 2.

## 10. Rollout

| Stage | Where | Who | Data allowed | Exit criteria |
|---|---|---|---|---|
| **1: Build and prove** | Local machine (Docker) | Owner only (the only library Reviewer); the compliance team approves the test set outside the system | Public legal texts and test questions only. **No real internal questions or internal documents** | EU and US library live; test set approved; quality bar (8.2) met |
| **2: Team use** | Operator's cloud account, chosen region | Compliance team | Real questions | Tenant login (SSO), cloud model, daily use |
| **Later** | Cloud | More jurisdictions (UK, UAE, HK, SG), then SaaS | — | Per-jurisdiction test sets meet the same bar |

## 11. Open questions

| # | Question | Owner |
|---|---|---|
| 1 | How long answer records are kept (financial-services record-keeping often requires 5+ years; keep everything until decided) | Compliance team |
| 2 | AWS region for stage 2 (provider decided: AWS, decision 38) | Owner / security, at stage 2 |
| 3 | Research items not yet verified: whether further GENIUS rules (beyond the OCC rule and Treasury's state-certification procedures) are final; MiCA review follow-up; conflicting CBUAE dates; Swiss bill status; Singapore timing (see research file) | Research follow-up |
| 4 | Which blocked sites (UAE CBUAE, DFSA, BMA, FCA PDF) allow automated access under their terms, or have a qualifying licensed mirror | Later phase |
| 5 | UAE jurisdiction tree: how CBUAE, VARA, ADGM and DIFC nest, and which federal rules apply inside the free zones | Research follow-up (before UAE phase) |

## 12. Decision log

| # | Decision | Choice |
|---|---|---|
| 1 | Product shape | Internal first, designed for SaaS |
| 2 | Main jobs (v1) | Direct Q&A and comparisons; designed for checklists and alerts |
| 3 | Law scope | Stablecoin rules plus referenced provisions only |
| 4 | Jurisdictions | EU, US (federal) and New York; then UK, UAE, HK, SG. Jurisdictions nest |
| 5 | Source types | Laws plus regulator material, labeled by authority (the label never changes); no commentary; licensed mirrors only as word-for-word fallback |
| 6 | Interpretation | Allowed on any answer and always on gaps, strictly separated from cited law |
| 7 | Ambition | Real first version for daily team use |
| 8 | Test set | Claude drafts, compliance team approves |
| 9 | Freshness | Daily or near-real-time, automatic |
| 10 | Bad-update protection | Automatic checks, "not yet reviewed" label until reviewed, reject action, daily summary |
| 11 | Time | Full version history; effective dates per provision with version default; contingent dates allowed; consolidated texts as versions |
| 12 | Model hosting | Claude through the operator's cloud account (long term) |
| 13 | Location now | Local only |
| 14 | Model access now | Anthropic API now, cloud later |
| 15 | Interface | Web app first, Slack later |
| 16 | Records | Permanent, self-contained record per answer (verbatim cited text, pseudonymous asker); designed for pin/export |
| 17 | Roles | Member, Admin (tenant); Reviewer (operator only) |
| 18 | Language | English only, official English texts |
| 19 | Quality bar | 100% supported claims (scored independently), 100% gaps admitted, ≥90% correct; date questions 100% / 100% / ≥90% |
| 20 | Stack | Java |
| 21 | Framework | Spring Boot + Spring AI (React frontend) |
| 22 | Citation precision | Cite and check against the deepest unit, search at paragraph level |
| 23 | Vague questions | Assume from profiles, show assumptions with their origin |
| 24 | Cross-references | Referenced provisions only, ingested and followed up to two steps |
| 25 | Blocked sources | Automated, browser fetcher only where allowed |
| 26 | Ingestion | Fully automated into a local archive that is the source of truth |
| 27 | Stage plan | Stage 1 local and solo; stage 2 cloud and team |
| 28 | Library review | Operator-only; one review status per version for all tenants |
| 29 | Profiles | Coins described by neutral coin facts with per-coin activities; token classification derived |
| 30 | Drafts in answers | Never in the law section; shown in a proposals section; future-date caveat |
| 31 | Archive layout | Organised by snapshot (fetch time), never by version |
| 32 | Deployables | Two (the ingester and Answering), separate databases, linked only by events; Answering holds the Library and is the only service with an API |
| 33 | Version identity | Official identifier + fingerprint of normalised legal text; changed text resets review; rebuilds into generations switched by a Reviewer |
| 34 | Embeddings | Self-hosted open-weights model in every stage |
| 35 | Events | Kafka with the namastack transactional outbox; each event points to a Version bundle; rebuilds end with a manifest |
| 36 | Review state | Owned by Answering, so a rejection is local and immediate; a final citability check shares the Answer record's transaction |
| 37 | Capacity | Per-role model rate limiter, leased Question queue, admission control; exact vector search first |
| 38 | Stage 2 cloud | AWS: Claude through Bedrock, Archive in S3 with Object Lock. Region decided at stage 2 |
| 39 | Stage 1 login | Username and password as in system design §18; OIDC per Tenant added in stage 2 |
| 40 | Why Java | Team expertise, and ops and enterprise fit ([ADR 0014](adr/0014-java-spring-stack.md)) |
| 41 | Evaluation in CI | `evaluationTest` is a merge gate on every pull request, in its own `src/evaluation-test` source set |
