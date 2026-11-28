# Competitive Landscape: Stablecoin Regulation Q&A Agent

**Checked on:** 2026-11-27
**Purpose:** Find out whether products like ours already exist, and where the white space is. "Ours" means the agent described in `docs/PRD.md`: answers from official primary sources only, citations to the deepest provision unit checked before display, law, drafts and analysis kept apart, answers as of any date, authority labels, immutable answer records, and jurisdiction comparisons.

**Method and confidence legend**
- **[V]**: Read on the vendor's or official body's own page during this research. The URL is given.
- **[R]**: Reported by a press release or trade press (for example fintech.global, FF News, LawNext), or seen only in a search-engine summary of the vendor's page. Treat it as a vendor claim that this research did not confirm.
- **[U]**: Unverified or unknown. See the "Could not verify" section.
- Every feature claim below is **what the vendor says**. No product was trialled, so "verified" means the claim was read on the vendor's own page, not that the feature was seen working.

---

## 1. Direct competitors: AI tools for crypto, stablecoin or digital-asset regulation

| Product | What it is | Crypto / stablecoin coverage | Jurisdictions | AI Q&A | Citation granularity | Version / as-of | Audit trail | Target customer | Pricing |
|---|---|---|---|---|---|---|---|---|---|
| **Bloomberg Regology** (Reggi) [1][2][3] | Regulatory intelligence and change-management platform with a generative-AI assistant, Reggi. Bloomberg Industry Group acquired it on 3 Jun 2026 [R][4]. | Has an industry page for crypto exchanges, DeFi, NFT and OTC desks. Its topic list includes "Digital Assets & Crypto (KYC, AML, unregistered securities)" [V]. No stablecoin-specific content was found. | US federal and all 50 states, plus international coverage. Claims more than 16M laws and regulations [V]. | Yes (Reggi) [V] | Claims "paragraph-level causal citation tracking" and "verifiable citations" [V] | Claims "automatic version control" [V]. Nothing seen on answering as of a past date. | Claims every alert, decision and approval is timestamped [V] | Compliance teams of any size | **Free** Reggi tier, US law only. **Professional** is $1,700 per user per month on a 3-year contract. **Enterprise** is quote-only and adds global coverage [V][3]. |
| **Vixio** (VIQ Assistant) [5][6][7] | Regulatory intelligence for payments, gambling and digital assets. Its RAG assistant, VIQ, answers from Vixio's own corpus. | The digital-assets page names "stablecoin issuance", MiCA and the FATF Travel Rule [V] | Claims "200+" jurisdictions, and elsewhere "246+" [V] | Yes [V] | Claims "pinpoint citations" to source text or to Vixio analyst reports [V] | Not stated | Claims a "verified audit trail" on updates [V]. The Trust Centre says VIQ outputs are "not reviewed individually prior to delivery" and that subscribers must verify them [V]. | Payments, gambling and digital-asset firms, banks, law firms | Not public |
| **Sherlocq** [8][9] | "AI-native regulatory intelligence" platform launched 13 May 2026, with US and Abu Dhabi offices [R]. Offers research, document gap assessment and sanctions intelligence. | Aimed at VASPs and digital-asset firms [V, founder op-ed]. Stablecoins not explicitly named. | Claims 30+, with emphasis on US, UK, UAE, SG and HK [R] | Yes. Web and mobile apps, plus connectors for Claude and ChatGPT [R]. | Claims "traceability back to the underlying material" and labels sources as primary or secondary and flags superseded guidance. These are framed as design principles, not as documented features [V, op-ed]. | Claims it flags superseded guidance [V, op-ed]. No as-of querying seen. | Auditability is stated as a goal [V, op-ed] | Compliance, legal and risk teams, and regulators | Not public |
| **Digital Asset Intelligence (DAI)** [10][11] | A "compliance readiness platform for digital asset markets", established 2024. It combines a rulebook library, scored jurisdiction assessments, a Travel Rule tracker, and advisory services. | Crypto-native. Stablecoins appear only incidentally, with no dedicated stablecoin module [V]. | 14 jurisdictions in the rulebook filters, about 27 in the Travel Rule tracker, including UAE/VARA, EU/MiCA, UK, US, SG, HK and Cayman [V] | Yes, "Ask the rulebook", marked "reference only" [V] | Claims it "cites the specific section, rulebook and jurisdiction behind every answer". Depth below section level is not stated. [V] | Shows "last verified" dates and rulebook versions, for example "VARA v2025, effective 5/19/2025" [V]. No as-of querying. | "Pending analyst review" flags and PDF export. No answer log was seen. [V] | Exchanges, VASPs, banks and fintechs | Free tier gives **1 AI query per day**. Paid tiers not seen. [V] |
| **ChainGPT Crypto Compliance Assistant** [12] | An AI advisory tool inside the ChainGPT web3 app, accessed by wallet login | Crypto licensing, KYC/AML, tax and securities classification [V] | Claims "more than 100 countries" [V] | Yes [V] | Claims "source-linked regulatory references", with no granularity stated [V] | Claims the knowledge base is "continuously updated". No versioning. [V] | Not stated | Crypto projects, exchanges and investors | Not stated |
| **Cardamon** (YC W25, London) [13] | AI co-pilot that turns regulation into obligations and product requirements | Lists crypto firms among its target customers. Which crypto rules it covers is not stated. [V] | Not stated | Yes, "ask specific questions about the underlying regulations" [V] | Line-by-line obligation mapping, exportable as CSV [V] | Not stated | Editable, saved mappings [V] | Fintechs, crypto firms, banks, insurers | Not public |
| **Reed Smith Aquarius** [14][15] | Law-firm platform for MiCA work: token classification, white-paper generation, due diligence and ESG disclosures, with legal review alongside [R] | MiCA (all token types). Planned for UK, UAE, HK and SG [R]. | EU. Not available to US-person issuers [R]. | Not a Q&A tool. Whether it uses AI is not stated [R]. | n/a | n/a | n/a | Token issuers | Not public |
| **ReguShield AI** [16] | Pre-seed EU startup, founded 2026. "Compliance Intelligence Infrastructure" that maps operational data against MiCA, AMLR, DORA and the AI Act. | CASPs under MiCA. Stablecoins not mentioned. [V] | EU | A "Compliance Copilot" is named but not described [V] | "Evidence-linked" outputs [V] | Not stated | Evidence tracking [V] | Fintechs and CASPs | Not public. Pre-revenue. [V] |
| **Custom "MiCA GPTs"** [17] | Hobbyist ChatGPT GPTs such as "MiCA Regulation Guide" and "MiCA Legal Guide" | MiCA | EU | Yes | None that can be relied on | None | None | Individuals | Need a ChatGPT subscription |

Crypto-industry vendors that are **not** regulation Q&A products:
- **Lukka** markets GENIUS Act *on-chain monitoring and evidence* (wallet screening, risk scores), not legal research [R][18].
- **Hacken Extractor** is on-chain AML and security monitoring "for MiCA/DORA", with no Q&A [R][19].
- **Sumsub "Summy"** is an AI copilot for KYC and fraud case work [R][20].
- **Elliptic** publishes a weekly "Crypto Regulatory Affairs" newsletter, which is editorial content [R][21].
- **TRM Labs** publishes an annual Global Crypto Policy Review covering 30 jurisdictions, with emphasis on stablecoins, plus quarterly roundtables. Both are reports, not tools. [R][22]
- **Notabene and Sumsub** publish free per-country Travel Rule tables (threshold, in-force date, self-hosted wallet rules) [R][23][24].
- **Payna** (YC W26) is an AI agent for US state licensing filings [V][25].

## 2. Free trackers (human-curated, no AI Q&A)

| Tracker | Coverage | Links to primary sources? | Versioning | Notes |
|---|---|---|---|---|
| Latham & Watkins MiCA tracker [26] | Every MiCA Level 1, 2 and 3 text, grouped by topic, each with a status label such as "In force", "Final text published — to be adopted" or "Proposal" | Yes: OJ, EUR-Lex, EBA and ESMA [V] | "Last updated 9 October 2026" only [V] | The closest free match to our "authority and status label" idea, but it is a static list. Latham also runs a US crypto policy tracker [R]. |
| Osborne Clarke MiCAR tracker [27] | MiCA texts | [U] | [U] | Not fetched |
| Atlantic Council Cryptocurrency Regulation Tracker [28] | 75 countries, one legal status each, with a stablecoin spotlight | No formal citations [V] | "Last updated September 2026" [V] | Policy overview |
| CryptoSlate "Crypto Laws" [29] | Claims 100+ jurisdiction profiles with links to official sources, launched June 2026 [R] | Claimed [R] | [U] | The page returned HTTP 403 |
| Stablecoin Tracker (stabletracker.org), from EY-Parthenon, STRIDE, Allium and others [30] | 200+ jurisdictions. Regulatory stage, licences and reserve-type rules, shown next to on-chain usage. | STRIDE taxonomy [R] | Monthly snapshots kept [R] | Open source, launched 29 Sep 2026 [R] |
| PwC Global Crypto Regulation Report (2026 edition; 2027 edition Oct 2026) [31] | Annual PDF, with a stablecoin chapter | Report | Annual | [R] |
| EY global stablecoin regulation comparison (PDF) [32] | Multi-jurisdiction comparison | Report | Point in time | [R] |

## 3. Adjacent: general legal AI and regtech

| Product | Crypto / MiCA | Primary-source grounding and citations | Version / as-of | Notes |
|---|---|---|---|---|
| **Harvey** [33][34] | EU law via an "EUR-Lex" source, merged into a "European Union Knowledge Source" by 27 Mar 2026. Also has EBA and Curia sources. [R] | Claims answers are "grounded in the original source material with citations to the most relevant sections" [R] | Not documented. The help-centre release notes need a login. [U] | General law-firm AI. Not built for compliance workflows. |
| **Lexis+ with Protégé** (replaced Lexis+ AI in early 2026) [35][36] | Not checked for MiCA [U] | "Linked citations" to Lexis content. Shepard's-based validation that the cited authority *exists*. Checking quotations and propositions against the source is described as a coming extension. [R] | Not documented | Its citation check confirms the source exists, not that it supports the sentence |
| **Westlaw / CoCounsel Deep Research** [37] | Not checked for MiCA [U] | Linked citations to Westlaw primary law. "Deep Research Verify" checks whether cited authority supports the assertions, listed for Westlaw Advantage UK in Jun 2026. [R] | Statutes Compare can diff two versions of a *statute*. Nothing found for regulations or as-of answers. [R] | Has the closest equivalent to our check that each sentence is supported by its citation |
| **vLex Vincent** [38] | EU legislation and case law claimed [R] | Cites only from the vLex database [R] | [U] | — |
| **Legora, Luminance, Bloomberg Law AI** | [U] | [U] | [U] | Not researched in depth. No evidence of crypto-specific or as-of features was found. |
| **CUBE RegPlatform** (bought the Thomson Reuters Regulatory Intelligence and Oden businesses in 2024) [39][40] | General financial-services coverage. Published a 2024 crypto compliance report. MiCA-specific features not found. [R] | "Analysis Coworker" answers natural-language queries over the firm's regulatory updates. Citations not mentioned. [R] | [U] | Horizon scanning and mapping to obligations, for banks and the mid-market |
| **AscentAI** [41] | Blog content aimed at crypto firms [R] | Obligation extraction from rule text [R] | [U] | Obligation and change management |
| **Archer** (bought Compliance.ai in Feb 2024) [42] | [U] | Maps regulatory changes to internal policies and controls [R] | [U] | Part of a GRC suite |
| **Norm Ai** [43][44] | Not mentioned [V] | Agents encode rules as decision logic and "identify the legal basis" for each decision [R] | [U] | Agentic checks on content and actions. Now also runs an AI-native law firm (Norm Law). Large-institution focus. |
| **Hadrius** [45] | One secondary report claims crypto ambitions [U] | — | — | SEC/FINRA communications compliance for RIAs and broker-dealers. Not a competitor. |

## 4. Free official tools

| Tool | What it gives | Gaps against our PRD |
|---|---|---|
| **ESMA Interactive Single Rulebook – MiCA** [46] | MiCA listed article by article (Titles III and IV included). Each article is tagged with its linked Q&A, GL, RTS, ITS, OP and DA. [V] | No version history or last-updated date. No AI. No dates per provision. [V] |
| **EBA Interactive Single Rulebook and Single Rulebook Q&A** [47] | A compendium of Level 1 text with related acts, guidance and Q&As, including MiCA. The EBA says it has "no legal effect". Q&As refer to provisions in force on their publication date and are not systematically reviewed after amendments. [R] | No as-of view. Q&A answers can go stale. |
| **EUR-Lex consolidated versions** [48][49] | "Show all versions" lists every consolidated version. A timeline on the document page links them. Each version is dated by the application date of its latest amendment. [R] | Versions are per act, not per provision. EUR-Lex says consolidated texts are documentation only, without legal force [48] (this research did not read that notice itself). Contingent dates are not modelled. |
| **eCFR point-in-time** [50] | Historical versions from Jan 2017 and a "Compare Dates" diff. A Versioner API sits at `ecfr.gov/api/versioner/v1`. [R] | eCFR is an editorial compilation, not the official legal edition, and it has no Q&A. The fetch was redirected to an "unblock" page. [U] |
| **Regulator chatbots** [51] | Jersey FSC's "Reggie" (beta) answers regulatory questions and gives source material. The Philippines SEC also runs a chatbot. [R] | Not found for ESMA, EBA, the US federal agencies or NYDFS [U] |

---

## 5. Comparison against our PRD differentiators

Legend: ✔ claimed by the vendor, ◐ partial or unclear, ✘ not found. A ✘ means "not seen in public material", not "proven absent".

| Differentiator (PRD) | Regology | Vixio VIQ | Sherlocq | DAI | Lexis Protégé | CoCounsel | Harvey | ESMA ISRB | EUR-Lex / eCFR | Latham tracker |
|---|---|---|---|---|---|---|---|---|---|---|
| Stablecoin focus (MiCA III/IV, GENIUS, NYDFS) | ✘ (general crypto) | ◐ | ◐ | ◐ | ✘ | ✘ | ✘ | ◐ (MiCA only) | n/a | ◐ (MiCA only) |
| Official primary sources only, fetched automatically | ◐ (own library) | ✘ (editorial corpus plus analysis) | ◐ | ◐ (summaries plus editorial) | ◐ (plus secondary) | ◐ | ✔ (EUR-Lex) | ✔ | ✔ | ✔ (links) |
| Citation to the deepest provision unit | ◐ (paragraph) | ◐ ("pinpoint") | ◐ | ◐ (section) | ◐ | ◐ | ◐ ("sections") | Article | n/a | Document |
| Each sentence checked against its cited text before display | ✘ | ✘ (outputs not reviewed) | ✘ | ✘ | ◐ (checks the source exists) | ◐ (Verify, UK) | ✘ | n/a | n/a | n/a |
| Law / drafts / analysis kept separate | ✘ | ✘ | ◐ (primary/secondary label) | ◐ ("DAI editorial" tags) | ✘ | ✘ | ✘ | ✘ | ✘ | ◐ (status labels) |
| Version history and answers as of any date, incl. contingent dates | ◐ (version control) | ✘ | ◐ ("superseded") | ◐ ("last verified") | ✘ | ◐ (statute diff) | ✘ | ✘ | ◐ (versions per act or part) | ✘ |
| Authority labels (Law / Binding rule / Guidance / Draft) | ✘ | ✘ | ◐ | ✘ | ✘ | ✘ | ✘ | ◐ (Q&A/GL/RTS tags) | ✘ | ✔ (status) |
| Immutable answer records with verbatim cited text | ◐ (timestamped workflow) | ◐ ("audit-ready") | ◐ (goal) | ✘ | ✘ | ✘ | ✘ | ✘ | ✘ | ✘ |
| Side-by-side jurisdiction comparison | ◐ | ◐ | ✔ (cross-border) | ✔ (scored) | ✘ | ✘ | ✘ | ✘ | ✘ | ✘ |
| Coin profile that derives a token classification | ✘ | ✘ | ✘ | ✘ | ✘ | ✘ | ✘ | ✘ | ✘ | ✘ (Reed Smith Aquarius does classification as a legal service) |

## 6. White space

1. **No product found specialises in stablecoin regulation across MiCA Titles III/IV, GENIUS plus its implementing rules, and NYDFS.** Crypto-native tools (DAI, ChainGPT, Sherlocq) cover licensing, AML and the Travel Rule in general. Generalist tools (Regology, Vixio, CUBE) cover crypto as one topic among many.
2. **No product found checks each answer sentence against the exact provision text before showing it.** The nearest are CoCounsel's "Deep Research Verify" (UK, and generic legal content) and Lexis's check that a cited source exists. Vixio explicitly puts verification on the subscriber.
3. **Answering "as of" a date, at provision level, with contingent effective dates, appears unaddressed.** EUR-Lex and eCFR give versions per document or part. Regology claims version control but no as-of querying. Nobody models contingent dates such as GENIUS's "earlier of 18 months or 120 days after final rules".
4. **Separating in-force law from drafts from analysis, with authority labels, is done only by static trackers** (Latham status labels, ESMA tags). No AI answer engine was found that structures its output this way.
5. **Immutable answer records that keep the verbatim cited text** for a regulator or audit. Competitors offer workflow audit trails, not records that freeze each answer.
6. **Deriving a token classification from coin facts** exists only as a law-firm service (Reed Smith Aquarius), not inside a Q&A agent.
7. **Primary sources only.** Most competitors blend their own editorial content (Vixio, DAI, Regology's commentary) with source text. "No commentary" is a real difference, but it may be a weakness in buyers' eyes (see open questions).

## 7. Biggest competitive threats

1. **Bloomberg Regology.** It has Bloomberg's backing, paragraph-level citation and version-control claims, crypto coverage, and a **free** Reggi tier for US law. It is the most plausible incumbent to add as-of answers and stablecoin content.
2. **Vixio.** It already pitches "stablecoin issuance", MiCA, "pinpoint citations" and "audit-ready traceability" to the same digital-asset and payments compliance buyers.
3. **Sherlocq.** Its positioning is almost identical to ours: traceable, cross-border, primary versus secondary sources, superseded guidance, regulators as customers. It already covers UAE, SG and HK, which are on our later roadmap, and ships connectors for Claude and ChatGPT.
4. **Thomson Reuters CoCounsel and LexisNexis Protégé.** Both are building citation verification ("Verify"), and law firms and in-house counsel already pay for them.
5. **Free and cheap substitutes.** The Latham tracker plus the ESMA ISRB plus EUR-Lex covers much of what EU users need without AI. DAI's free tier, and general LLMs with web search, set price expectations.
6. **CUBE.** It has a large base of bank customers and natural-language "coworkers", and could add a crypto module.

## 8. Open questions

- Do Regology's "automatic version control" and "paragraph-level citation" support asking about past dates? A demo or trial is needed.
- What citation depth does Vixio's "pinpoint citation" actually reach (article, paragraph or point), and how much of its corpus is primary text versus Vixio commentary?
- Does Sherlocq actually implement the primary/secondary and superseded labelling it describes, and how deep does its EU and US stablecoin coverage go?
- Is CoCounsel's "Deep Research Verify" available outside Westlaw Advantage UK, and does it cover EU regulations?
- Do Harvey's EU Knowledge Source and Lexis/Westlaw hold consolidated MiCA versions and EBA RTS at article or paragraph level? The Harvey help centre needs a login.
- Will buyers accept "no commentary"? Competitors treat expert analysis as a selling point.
- Do the free-tier economics of Regology (US) and DAI cap what we can charge for internal-tool-to-SaaS pricing?

## 9. Could not verify

- **CryptoSlate Crypto Laws:** the pages returned HTTP 403, so only the press-release summaries were seen.
- **Harvey help centre:** release notes need a login. Claims come from search summaries of Harvey's pages.
- **eCFR developer page:** the fetch was redirected to `unblock.federalregister.gov`, so the point-in-time and Versioner API details come from secondary guides.
- **Not checked, or nothing relevant found:**
  - Chainalysis regulatory tracker, Global Digital Finance, Blockchain Association trackers, CoinDesk and The Block policy trackers.
  - Merkle Science, Hummingbird and ComplyAdvantage (only AML-screening material surfaced).
  - Deloitte and EY interactive trackers (only an EY PDF surfaced), Osborne Clarke tracker contents.
  - Legora, Luminance and Bloomberg Law AI features.
- **Taken from trade press or search summaries only:**
  - Regology acquisition date.
  - Sherlocq's launch details and jurisdiction count.
  - CUBE's coworker features.
  - Lexis citation-validation stages.
  - CoCounsel Verify.
  - Reed Smith Aquarius scope.
  - The Stablecoin Tracker.
- **Pricing:** seen only for Regology's tiers and DAI's free tier. Every other vendor is "book a demo".
- **Vixio's jurisdiction count** is inconsistent on its own page (200+ vs 246+).
- **DAI pricing page:** paid tiers not retrieved.
- **No product was tried.** Every capability above is a vendor claim.

---

## Sources

1. Regology crypto page: https://regology.com/industries/cryptocurrency
2. Regology llms.txt: https://regology.com/llms-txt
3. Regology pricing: https://regology.com/pricing
4. Bloomberg Industry Group acquires Regology: https://www.bloombergindustry.com/press-releases/bloomberg-industry-group-regology/ ; https://regology.com/regology-bloomberg-acquisition-faq
5. Vixio digital assets: https://vixio.com/digital-assets
6. Vixio AI regulatory assistant: https://vixio.com/ai-regulatory-assistant
7. Vixio Trust Centre, responsible AI: https://trust.vixio.com/responsible-ai
8. Sherlocq launch press release: https://tools.prnewswire.com/en-us/live/20813/release/20260513EN58439 ; https://fintech.global/2026/05/13/sherlocq-launches-ai-regulatory-intelligence-platform/
9. Sherlocq founder op-ed: https://www.unlock-bc.com/en/ai-native-regulatory-intelligence-for-crypto-compliance
10. DAI compliance hub: https://daiintelligence.com/compliance-hub
11. DAI services: https://daiintelligence.com/services
12. ChainGPT Crypto Compliance Assistant: https://docs.chaingpt.org/ai-tools-and-applications/crypto-compliance-assistant
13. Cardamon (YC): https://www.ycombinator.com/companies/cardamon
14. Reed Smith Aquarius press release: https://www.reedsmith.com/news/reed-smith-legal-solutions-launches-aquarius-the-market-leading-legal-services-platform-for-the-crypto-asset-industry/ ; https://aquarius.reedsmith.com/
15. Cointelegraph on Aquarius: https://cointelegraph.com/news/global-law-firm-mica-compliance-tool-crypto-companies-navigate-new-eu-rules
16. ReguShield AI media kit: https://regushield.ai/media-kit
17. MiCA Regulation Guide GPT: https://gptstore.ai/gpts/WGBRQfx98B-mica-regulation-guide
18. Lukka GENIUS Act: https://lukka.tech/genius-act-demystified-lukka/
19. Hacken Extractor: https://crypto.news/blockchain-auditor-hacken-launches-ai-powered-mica-compliance-tool-for-crypto-firms/
20. Sumsub Summy: https://sumsub.com/newsroom/sumsub-debuts-ai-copilot-to-transform-compliance-workflows-and-fraud-investigations/
21. Elliptic Crypto Regulatory Affairs: https://www.elliptic.co/blog/analysis/stablecoins-recent-global-regulatory-developments-and-compliance-implications
22. TRM Global Crypto Policy Review: https://trmlabs.com/reports-and-whitepapers/global-crypto-policy-review-outlook-2025-26
23. Notabene regulations: https://notabene.id/regulations
24. Sumsub jurisdiction requirements: https://docs.sumsub.com/lang-zh_CN/docs/jurisdictions
25. Payna (YC): https://www.ycombinator.com/companies/payna
26. Latham MiCA tracker: https://www.lw.com/en/markets-in-crypto-assets-regulation-tracker/mica-all-texts ; US tracker: https://www.lw.com/US-crypto-policy-tracker
27. Osborne Clarke MiCAR tracker: https://www.osborneclarke.com/micar-tracker
28. Atlantic Council tracker: https://www.atlanticcouncil.org/programs/geoeconomics-center/cryptoregulationtracker/
29. CryptoSlate Crypto Laws: https://cryptoslate.com/crypto-laws/ (HTTP 403)
30. Stablecoin Tracker announcement: https://ffnews.com/news/open-source-tracker-maps-stablecoin-usage-corridors-and-live-rules-by-country-1d1eabe1
31. PwC Global Crypto Regulation Report: https://legal.pwc.de/en/services/pwc-legals-eu-regulatory-compliance-operations/pwcs-global-crypto-regulation-report
32. EY stablecoin comparison: https://www.ey.com/content/dam/ey-unified-site/ey-com/en-gl/industries/banking-capital-markets/documents/ey-gl-global-stablecoin-regulation-comparison-09-2025.pdf
33. Harvey EUR-Lex release note: https://help.harvey.ai/release-notes/changes-to-eur-lex-knowledge-source (login required)
34. Harvey research: https://harvey.ai/products/research ; https://www.harvey.ai/en-US/blog/100-knowledge-sources-available-in-harvey
35. Lexis citation validation: https://www.lexisnexis.com/community/infopro/b/researchtip/posts/authority-matters-cite-checking-verification-in-the-ai-era
36. LawNext on Protégé: https://www.lawnext.com/2026/05/lexisnexis-expands-lexis-with-protege-adding-agentic-skills-collaboration-workrooms-and-customer-held-encryption-keys.html
37. CoCounsel June 2026 releases: https://www.thomsonreuters.com/en-us/posts/innovation/cocounsel-legal-june-2026-releases/ ; Deep Research: https://www.thomsonreuters.com/en-us/help/cocounsel/legal/navigation/skills-and-workflows/skills-prompts-workflows/westlaw-deep-research.html
38. vLex EU coverage: https://iguazu.vlex.com/coverage/european-union ; https://vlex.com/vincent/
39. CUBE RegPlatform Intel press release: https://www.prnewswire.com/apac/news-releases/cube-launches-regplatform-intel-to-transform-the-mid-market-regulatory-intelligence-landscape-in-financial-services-302423875.html
40. CUBE Coworkers (trade press): https://fintech.global/2026/09/02/cube-turns-regulatory-overload-into-an-ai-advantage/
41. AscentAI: https://www.ascentregtech.com/blog/crypto-now-sits-at-the-adults-table-of-regulatory-compliance/
42. Archer acquires Compliance.ai: https://www.archerirm.com/press-releases/archer-acquires-compliance-ai-to-drive-ai-powered-regulatory-compliance-and-risk-management
43. Norm Ai: https://www.norm.ai/
44. Norm Ai agents: https://norm.ai/ai-agents
45. Hadrius (YC): https://www.ycombinator.com/launches/IEF-hadrius-sec-regulatory-compliance-powered-by-ai
46. ESMA ISRB MiCA: https://www.esma.europa.eu/publications-and-data/interactive-single-rulebook/mica
47. EBA ISRB and Q&A: https://www.eba.europa.eu/regulation-and-policy/single-rulebook/interactive-single-rulebook ; https://www.eba.europa.eu/single-rulebook-qa
48. EUR-Lex consolidated texts: https://eur-lex.europa.eu/collection/eu-law/consleg.html ; https://eur-lex.europa.eu/content/legis/avis_consolidation.html
49. EUR-Lex consolidation methodology: https://eurlex.europa.eu/content/intro/collection/Methodology-on-Consolidation.pdf
50. eCFR developer resources: https://www.ecfr.gov/reader-aids/ecfr-developer-resources (redirected) ; GWU guide: https://law.gwu.libguides.com/federalregulatory/updating
51. Jersey FSC "Reggie": https://www.jerseyfsc.org/news-and-events/meet-reggie-in-beta/
