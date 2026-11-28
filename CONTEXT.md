# Stablecoin Regulation Compliance Agent

A research aid that answers questions about stablecoin regulation across jurisdictions. It uses only official texts, cites every legal statement to the exact provision, and ties each citation to the version of the text in effect on a chosen date.

## Language

### The law and where it comes from

**Jurisdiction**:
A territory with its own body of stablecoin law, at the level where rules actually differ: EU, US (federal), New York, UK, ADGM, DIFC, Dubai (VARA), Hong Kong, Singapore. **Jurisdictions** nest: New York sits inside US. Choosing a **Jurisdiction** also brings in its **Parent jurisdictions**, because their law applies there too.
_Avoid_: country, region, market, regulator (as a stand-in for a territory)

**Parent jurisdiction**:
The **Jurisdiction** that directly contains another one, whose law also applies inside it (US is the parent of New York).
_Avoid_: umbrella, top-level jurisdiction

**Regulator**:
A public body that authorises or supervises stablecoin activity in a jurisdiction (OCC, EBA, an NCA, NYDFS, VARA, HKMA).
_Avoid_: authority (taken by **Authority label**), agency, supervisor

**Adopting body**:
The body that formally adopted an **Instrument** (the European Parliament and Council, Congress, the OCC, the EBA). It may or may not be a **Regulator**.
_Avoid_: issuer (taken by **Issuer**), author, publisher

**Instrument**:
A single official text with its own official identifier, such as MiCA (CELEX 32023R1114), an RTS, an EBA guideline, a single EBA or ESMA Q&A, a Federal Register rule document, or the NYDFS 2022 Industry Letter.
_Avoid_: document, source, act, regulation (as a generic word)

**Instrument type**:
The formal kind of an **Instrument**: regulation, statute, RTS, ITS, final rule, proposed rule, guideline, Q&A, consultation paper. It is not the same as its **Authority label**.
_Avoid_: document type, source type

**Official identifier**:
The identifier the **Adopting body** or official publisher assigns to an **Instrument**: CELEX number, Public Law number, Federal Register document number, CFR part, Cap. number.
_Avoid_: ID, reference number

**Provision**:
A citable unit of an **Instrument** at any level of its structure: Title, Chapter, Article, paragraph or point (EU); section, subsection, paragraph or subparagraph (US).
_Avoid_: clause, rule, section (as a generic word)

**Deepest unit**:
The lowest-level **Provision** that the text actually has at a given spot, such as Art. 36(1)(a) or § 4(a)(1)(A). **Citations** point here.
_Avoid_: leaf, atomic provision

**Provision path**:
The lasting address of a **Provision**, built from its **Instrument**'s **Official identifier** and its structural position (for example `32023R1114/Art.36/1/a`). It stays the same however the text is parsed.
_Avoid_: provision ID, anchor, locator

**Passage**:
The paragraph-level piece of text, with its parent headings, that is retrieved and checked against. A **Passage** contains one or more **Deepest units**.
_Avoid_: chunk, snippet, excerpt

**Cross-reference**:
An explicit reference written in one **Provision** that points to another **Provision** or **Instrument**.
_Avoid_: link, citation (taken by **Citation**)

**Interprets**:
The link from a **Guidance** **Instrument** (such as one Q&A) to the **Provision** it gives guidance on (EBA Q&A 2024_7182 interprets MiCA Art. 36).
_Avoid_: relates to, about, cross-reference (that is written in the text itself)

**Referenced provision**:
A **Provision** of a non-stablecoin law that is in the **Library** only because an in-scope **Provision** cross-references it, directly or through one more **Cross-reference** (up to two steps). An example is the travel-rule provisions MiCA points to.
_Avoid_: dependency, related law

**Act reference**:
A **Cross-reference** to a whole **Instrument** with no **Provision** named ("authorised under Directive 2009/110/EC"). For these, the **Library** keeps the referenced **Instrument**'s title, identifier and status, but not its text.
_Avoid_: general reference, blanket reference

**Library**:
The shared collection of **Instruments**, **Versions** and **Provisions** that every **Tenant** reads from.
_Avoid_: corpus, knowledge base, database

**Official source**:
A channel run by an **Adopting body** or official publisher that the system fetches from, such as EU Cellar, the Federal Register API or govinfo.
_Avoid_: feed, site, provider

**Licensed mirror**:
A licensed third-party channel that republishes an **Official source**'s text word for word, with no editorial content, and is registered as standing in for that source (for example the Thomson Reuters-hosted CBUAE rulebook). **Citations** that come through it say *"via licensed mirror of [official source]"*.
_Avoid_: data feed, aggregator, secondary source

**Not covered**:
The state of an **Official source** that the system deliberately does not fetch, because the source's terms or robots rules don't allow automated access.
_Avoid_: blocked, unsupported

### Time and versions

**Snapshot**:
The exact bytes fetched from an **Official source** at one moment, stored with their fetch metadata.
_Avoid_: download, file, version (taken by **Version**)

**Archive**:
The permanent store of every **Snapshot**. It is the source of truth that everything else is rebuilt from.
_Avoid_: cache, raw store

**Fingerprint**:
A content hash of a **Snapshot**'s bytes, of a **Passage**'s exact text, of a **Version**'s normalised legal text, or of an **Answer record**'s content.
_Avoid_: checksum, hash, digest

**Version**:
The text of an **Instrument** as it stands over one continuous **Effective period**. A new **Snapshot** creates a new **Version** only if the legal text has changed. A **Version** is identified by its **Instrument**'s **Official identifier** plus the **Fingerprint** of its normalised legal text, so the identity survives a rebuild from the **Archive**. A separate content **Fingerprint** covers what the parser derives from the text (dates, structure, **Amendment targets**, **Cross-references**); if it changes, the **Version** is replaced and its **Review status** goes back to *not yet reviewed*.
_Avoid_: revision, edition, snapshot

**Authentic text**:
The text that has legal force: the Official Journal text of an EU act, or an **Amending instrument** as adopted.
_Avoid_: original, official version (on its own)

**Consolidated text**:
An official but non-authentic merge of an **Instrument** with all **Amending instruments** up to a date, such as the EUR-Lex consolidated MiCA or the eCFR. A **Consolidated text** can serve as a **Version** if it records the **Amending instruments** behind it, and its **Citations** name the **Authentic text** they rest on.
_Avoid_: codified text, current text, merged version

**Amending instrument**:
An **Instrument** that changes the text of another **Instrument**. It is in the **Library** in its own right, it records which **Provisions** it changes (its **Amendment targets**), and every **Version** built from it records it.
_Avoid_: amendment (for the instrument itself), patch

**Amendment target**:
A **Provision** that an **Amending instrument** says it changes ("in Article 36, paragraph 1 is replaced by…").
_Avoid_: affected provision, touched provision

**Pending consolidation**:
The state of an **Amendment target** whose change has taken effect but is not yet in any **Consolidated text**. Such a **Provision** is cited from the **Amending instrument**, never from the outdated **Consolidated text**.
_Avoid_: stale, unmerged, out of date

**Entry into force**:
The date an **Instrument** legally comes into existence. It can be earlier than its **Effective date**: MiCA entered into force on 29 Jun 2023, but Titles III and IV applied from 30 Jun 2024.
_Avoid_: in force (on its own), enactment

**Effective date**:
The date from which a **Provision** legally applies to the people it addresses. Sources call this "application", "commencement" or "effective"; they all mean the same thing here. It is either fixed or a **Contingent effective date**.
_Avoid_: in-force date, start date, go-live

**Contingent effective date**:
An **Effective date** that depends on a condition in the text. It is stored as the condition, quoted from the source, plus the latest possible date if the text gives one (GENIUS: 18 Jan 2027, or 120 days after the final implementing rules if that is earlier). Once the condition is met, it becomes a fixed date in a new **Version**.
_Avoid_: expected date, estimated date, provisional date

**Effective period**:
The span during which a **Provision** applies, from its **Effective date** to the day before it stops applying. It is open-ended if nothing has ended it yet. By default a **Provision** takes its **Version**'s **Effective period**, unless the text sets its own dates (MiCA Art. 149(3), GENIUS Sec. 3(b)).
_Avoid_: validity, lifetime

**Default effective period**:
A **Version**'s **Effective period**: from its **Effective date** until the next **Version** takes over. Every **Provision** of the **Version** has this period unless the text sets its own dates.
_Avoid_: document dates, version dates

**Legal status**:
Where a **Provision** stands on a given **As-of date**: *not yet effective*, *effective*, or *no longer effective*. A **Draft** has no **Legal status**. It is always *proposed, not in force*.
_Avoid_: status (on its own), state

**Finalised by**:
The link from a **Draft** **Instrument** to the separate **Instrument** that adopted it (the OCC proposed rule of Mar 2026 is finalised by the OCC final rule of Oct 2026).
_Avoid_: superseded by, replaced by, became

**Withdrawn by**:
The link from an **Instrument** to the **Instrument** that ended it, from a stated date. After that date the withdrawn **Instrument** is *no longer effective* (the NYDFS 2022 Industry Letter is withdrawn by 23 NYCRR Part 202).
_Avoid_: superseded by, repealed by (unless the source uses that word), revoked

**Superseded**:
Describes a **Version** whose **Effective period** has ended because a later **Version** of the same **Instrument** replaced it.
_Avoid_: obsolete, replaced, archived

**Citability timeline**:
The precomputed record, for every **Deepest unit**, of which **Version** can be cited over which period and with which **Legal status**, including where the cited text comes from during **Pending consolidation**. It is recalculated whenever a **Version**, rejection, *withdrawn by* link or **Amendment target** changes it, and retrieval filters on it for the **As-of date**.
_Avoid_: validity table, effective index

**Generation**:
One complete build of the **Library** from the **Archive**. Exactly one **Generation** is active and served. A rebuild is loaded into a new one alongside, and it becomes active only when a **Reviewer** approves the switch.
_Avoid_: build, index version, library version

**Version bundle**:
The immutable file the ingester writes for one parsed **Version**: its metadata, **Provisions**, **Passages**, **Cross-references**, **Effective dates**, **Amendment targets** and embeddings. An event points to it, and Answering loads it in one transaction. It is derived from the **Archive** and can be regenerated.
_Avoid_: payload, export, dump

**Rebuild manifest**:
The list of every **Version** identity in one rebuild, written by the ingester when the rebuild finishes. Answering checks it has loaded all of them before a **Generation** can be switched.
_Avoid_: index file, checklist

**Rebuild diff**:
The comparison between a new **Generation** and the active one: **Versions** added, removed, and re-parsed with their **Review status** reset. A **Reviewer** reads it before approving the switch.
_Avoid_: migration report, changelog

**As-of date**:
The date for which an **Answer** states the law. It defaults to today and may be any past or future date.
_Avoid_: query date, reference date, point in time

**Source freshness**:
The time of the last successful fetch from one **Official source**.
_Avoid_: last updated, sync time

**Jurisdiction freshness**:
The oldest **Source freshness** among the **Official sources** an **Answer** used for one **Jurisdiction**. It is shown on the **Answer** for each **Jurisdiction** involved (*"US-federal sources as of 24 Nov 2026"*).
_Avoid_: jurisdiction last updated, newest update

**Stale**:
Describes an **Official source** whose **Source freshness** is older than its expected fetch frequency allows. It is marked on every **Answer** that relies on it.
_Avoid_: outdated, expired, down

### Trust and labels

**Authority label**:
The legal weight of an **Instrument**, exactly one of **Law**, **Binding rule**, **Guidance** or **Draft**. It never changes over an **Instrument**'s life, and it is shown next to every **Citation**.
_Avoid_: source type, status, tier

**Law**:
An **Authority label** for primary legislation: regulations, statutes, ordinances.

**Binding rule**:
An **Authority label** for secondary rules with legal force: RTS and ITS, final agency rules, rulebooks.

**Guidance**:
An **Authority label** for official, non-binding or comply-or-explain material: guidelines, official Q&As, FAQs.

**Draft**:
An **Authority label** for proposed rules and consultation papers. These are never in force, and a final draft RTS submitted to the Commission is still a **Draft**.
_Avoid_: proposal (as a label), pending

**Language standing**:
The legal weight of the English text of an **Instrument**: *authentic*, *equally authentic* with other languages, or *official translation* where another language prevails.
_Avoid_: translation status

**Quality check**:
An automatic check that a **Snapshot** must pass before it goes live. It checks that numbering holds together, dates are present, the source address is official, and the **Authority label** is consistent.
_Avoid_: validation, lint

**Held back**:
Describes a **Snapshot** that failed a **Quality check** and so is not live.
_Avoid_: quarantined, rejected, failed

**Review status**:
Where a **Version** stands with **Reviewers**: *not yet reviewed*, *reviewed* or *rejected*. There is one **Review status** per **Version**, and it is the same for every **Tenant**. Every new **Version** starts as *not yet reviewed* and stays that way until a **Reviewer** acts. The status never expires with time.
_Avoid_: approval, verified, checked

**Rejected**:
The **Review status** of a **Version** that a **Reviewer** found wrong, for example a mis-parse, missing text or wrong dates. A **Rejected** **Version** can't be cited, and the **Version** before it applies again.
_Avoid_: withdrawn, deleted, held back (that comes from failing a **Quality check**, before going live)

### Answers

**Question**:
What a **User** asks, together with its **As-of date** and **Assumptions**.
_Avoid_: query, prompt, request

**Answer**:
The response to a **Question**. It is made of a **Law section**, an optional **Proposals section** and an optional **Analysis section**.
_Avoid_: response, reply, result

**Law section**:
The "What the law says" part of an **Answer**. Every sentence in it is a **Supported claim** with at least one **Citation**. It cites only adopted **Instruments**, never a **Draft**.
_Avoid_: answer body, summary, findings

**Proposals section**:
The *"Proposed, not in force"* part of an **Answer**. It lists the relevant **Drafts** with their own **Citations**. **Drafts** appear only here or in the **Analysis section**, never in the **Law section**.
_Avoid_: pending rules, upcoming law, outlook

**Future-date caveat**:
The fixed line on every **Answer** with a future **As-of date**: *"Based on texts adopted as of [today]; later changes are not known."*
_Avoid_: disclaimer, forecast note

**Analysis section**:
The "Analysis (not legal advice)" part of an **Answer**: labeled interpretation that states its uncertainty. It is never authoritative. It appears on any **Answer** where it adds something, and always on a **Gap**, unless an **Admin** has switched it off for that **User** or **Role**.
_Avoid_: opinion, advice, commentary

**Citation**:
A pointer from a sentence in the **Law section** to a **Deepest unit** in a specific **Version**. It is shown with its **Authority label**, **Effective period** and **Review status**.
_Avoid_: source, reference, footnote

**Supported claim**:
A **Law section** sentence that has been checked and shown to be backed by the exact **Deepest unit** its **Citation** names. The surrounding **Passage** is read only for context, such as lead-in words and defined terms; it never counts as backing.
_Avoid_: grounded sentence, verified fact

**Gap**:
A **Question**, or part of one, that the **Library** does not directly address. The **Answer** says *"Not directly addressed"* and shows the closest **Provisions**.
_Avoid_: unknown, no answer, miss

**Library gap**:
A **Gap** caused by a needed **Provision** being outside the **Library** (*"depends on Regulation X Art. Y, which is not in the library"*).
_Avoid_: missing source

**Comparison**:
An **Answer** covering several **Jurisdictions**. Each **Jurisdiction** is retrieved separately, nested ones included, and the results are shown side by side with **Citations** in every cell. "EU vs US" gives separate columns for US federal and New York.
_Avoid_: matrix, diff

**Assumption**:
A missing detail of a **Question** that the system filled in from a **Profile**. **Assumptions** are shown at the top of the **Answer** with the **Profile** each came from (*"Assuming: EU (your profile), EUR coin issuer (tenant profile)"*). Editing one changes only that **Question**.
_Avoid_: default, inferred context

**Clarifying question**:
One short question the system asks back when a missing detail would change the **Answer** and no **Profile** can supply it.
_Avoid_: follow-up

**Answer record**:
The permanent record of one **Answer** that can't be edited. It holds the **Question**, **Asker reference**, time, **Assumptions**, **As-of date**, full **Answer**, a verbatim copy of each cited **Passage** with its **Provision path**, **Version**, **Fingerprint** and **Review status**, and the model used. It is complete without the **Library**.
_Avoid_: log entry, history, transcript, audit log

**Asker reference**:
The tenant-scoped pseudonym an **Answer record** stores in place of the asking **User**'s identity. The link from the reference to the person is held separately and can be cut.
_Avoid_: user ID, asker, author

**Erasure**:
Cutting the link between an **Asker reference** and a person, so that their **Answer records** survive for audit but no longer identify them. No **Answer record**'s content changes.
_Avoid_: deletion, anonymisation, redaction

**Review log**:
The record of who reviewed or rejected which **Version**, when, and, for a rejection, why.
_Avoid_: audit trail, approval history

### People, tenancy and stablecoin facts

**Operator**:
The organisation that runs the system and maintains the **Library**.
_Avoid_: company, tool owner, vendor

**Tenant**:
A customer organisation whose **Questions**, **Answer records** and **Profiles** are kept separate from every other **Tenant**'s. In stage 1 there is exactly one **Tenant**.
_Avoid_: company, client, organisation, account

**User**:
A person who can log in to a **Tenant**.
_Avoid_: member, account

**Role**:
What a **User** may do inside a **Tenant**: **Member** or **Admin**. **Reviewer** is not a **Tenant** role.
_Avoid_: permission, group, "User" as a role name

**Member**:
The basic **Tenant** **Role**: ask **Questions**, view **Answers** and their sources, and manage one's own **User profile**.
_Avoid_: user (as a role), standard user, basic user

**Admin**:
The **Tenant** **Role** that can do everything a **Member** can, and also manages **Users**, the **Tenant profile** and settings (such as switching off the **Analysis section**).
_Avoid_: owner, superuser, tool owner

**Reviewer**:
A person acting for the **Operator** who reviews **Versions** in the shared **Library** and approves **Test-set** answers. A Reviewer's review counts for every **Tenant**. No **Tenant** role can change a **Review status**.
_Avoid_: approver, checker, tenant reviewer

**Tenant profile**:
A **Tenant**'s default context: **Jurisdictions** and **Coins**, each **Coin** with the **Business activities** the **Tenant** performs for it.
_Avoid_: company profile, org settings

**User profile**:
One **User**'s own defaults. It can only narrow the **Tenant profile**'s **Coins** and **Business activities**, never add to them, but it may set any default **Jurisdictions**. Anything stated in a **Question** overrides both profiles.
_Avoid_: preferences, settings

**Profile**:
A **Tenant profile** or a **User profile**, whichever one supplies an **Assumption**.

**Issuer**:
An entity that issues a stablecoin. Issuing is one of the **Business activities**, and only a **Tenant**'s own **Coins** have it.
_Avoid_: using "issuer" for an **Adopting body**

**Coin**:
A specific stablecoin recorded in a **Tenant profile**, described by its **Coin facts** and the **Business activities** the **Tenant** performs for it. It may be the **Tenant**'s own coin or a third-party coin it deals in (USDC held in custody).
_Avoid_: token, product, asset

**Coin facts**:
The law-neutral description of a **Coin**: reference currency (single or basket), what backs it, and whether it is algorithmic.
_Avoid_: token type, coin attributes, metadata

**Token classification**:
The legal category a **Coin** falls into under one **Jurisdiction**'s law: EMT or ART under MiCA, payment stablecoin under GENIUS, FRVA under VARA, FRT under ADGM. It is worked out from **Coin facts**, never entered by hand, and appears among the **Assumptions** so that it can be corrected.
_Avoid_: token type, coin type, asset class, stablecoin type

**Business activity**:
A regulated role a **Tenant** performs for one particular **Coin**: issuer, custodian, exchange, and so on. **Business activities** are always tied to a **Coin**, never recorded for the **Tenant** as a whole.
_Avoid_: business model, service, line of business

**Test set**:
The set of about 150 **Questions** that every change to the system is scored against. Each has an **Approved answer**.
_Avoid_: eval, benchmark, golden set

**Approved answer**:
The compliance-approved reference answer to a **Test set** **Question**. It records which **Provision** backs each key claim, so that **Citations** can be scored independently of the system's own checks, and who approved it and when.
_Avoid_: expected output, gold answer, ground truth

**Daily summary**:
The daily report to **Reviewers** listing new and changed **Versions**, **Held back** **Snapshots**, failed fetches, **Answer records** that cited a **Version** that has since been **Rejected**, and **Versions** still *not yet reviewed* after a set age.
_Avoid_: digest, alert, change alert (a separate, future user-facing feature)
