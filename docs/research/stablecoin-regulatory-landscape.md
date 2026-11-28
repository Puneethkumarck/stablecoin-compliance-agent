# Stablecoin Regulatory Landscape: Primary-Source Map

**As of:** 2026-11-27
**Purpose:** Groundwork for a citation-grounded compliance Q&A agent. The file records what each jurisdiction has enacted, which documents are authoritative, what format they come in, and how to track updates.

**Method and confidence legend**
- **[V]**: Verified directly against the primary source during this research, either the official text or an official machine endpoint. The URL is given.
- **[R]**: Taken from a regulator or government page as summarised by a fetch or search tool. The source is official, but this research did not read the full legal text.
- **[U]**: Unknown or not verified. See the Open Items section. Nothing has been filled in from memory.

---

## 1. European Union: MiCA (Regulation (EU) 2023/1114), Titles III (ARTs) and IV (EMTs)

**Framework and regulators**
- Regulation (EU) 2023/1114 on markets in crypto-assets (MiCA), dated 31 May 2023 and published in OJ L 150, 9.6.2023, p. 40. **[V]**
- Title III covers asset-referenced tokens (ARTs) and Title IV covers e-money tokens (EMTs).
- National competent authorities (NCAs) authorise and supervise issuers. The **EBA** directly supervises *significant* ARTs and EMTs and drafts most of the Title III/IV RTS and ITS. **ESMA** keeps the MiCA register and covers CASP-side rules.

**Legal status: in force** **[V]** (Art. 149 and Art. 143, read from the Cellar XHTML)
- Entry into force on the 20th day after OJ publication, which is 29 June 2023. The empowerment articles applied from 29 June 2023.
- **Titles III and IV have applied since 30 June 2024** (Art. 149(3)). The rest of the Regulation has applied since 30 December 2024.
- Transitional rules for ART issuers (Art. 143(4) and (5)): issuers that were already issuing before 30 June 2024 could continue if they applied or notified before 30 July 2024.
- The CASP grandfathering period (Art. 143(3)) ran until 1 July 2026 at the latest. It has now ended. ESMA confirms the transitional period expired EU-wide on 1 July 2026. **[R]**
- Trading platforms must have white papers in place for legacy non-ART/EMT tokens by 31 December 2027 (Art. 143(2)(b)). **[V]**

**Primary sources**

| Document | Official URL |
|---|---|
| MiCA consolidated or OJ text (EUR-Lex) | https://eur-lex.europa.eu/eli/reg/2023/1114/oj/eng |
| Same text via the Cellar machine endpoint (works without a browser) | `http://publications.europa.eu/resource/celex/32023R1114` with `Accept: application/xhtml+xml` and `Accept-Language: eng` **[V]** |

Delegated and implementing acts that matter most for Titles III and IV are listed below. All are in the OJ, and their CELEX numbers were returned by a Cellar SPARQL query for acts "based on" 32023R1114. **[V]**

| CELEX | Subject |
|---|---|
| 32024R1506 | Criteria for classifying ARTs and EMTs as significant |
| 32024R1503 | EBA supervisory fees on significant ART and EMT issuers |
| 32024R1504 | EBA procedural rules for fines and periodic penalties |
| 32024R1507 | Product-intervention criteria for ESMA, EBA and NCAs |
| 32024R2902 (ITS) | Reporting on ARTs and EMTs denominated in a non-EU currency |
| 32024R2984 (ITS) | Forms, formats and templates for crypto-asset white papers |
| 32025R0293 | Complaints handling by ART issuers |
| 32025R0298 | Methodology to estimate transactions in non-EU-currency ARTs and EMTs used as a means of exchange |
| 32025R0413 | Qualifying holdings in ART issuers |
| 32025R0415 | Own-funds adjustment and stress testing for ART and EMT issuers |
| 32025R0418 | Remuneration governance for significant issuers |
| 32025R0419 | Procedure and timeframe for adjusting own funds |
| 32025R0421 | White-paper classification data and machine-readability |
| 32025R0297 | Supervisory colleges |
| 32025R1125 and 32025R1126 (ITS) | ART authorisation application content and forms |
| 32025R1141 | Conflicts of interest for ART issuers |
| 32025R1264 | Minimum content of liquidity management policy for ART and EMT issuers |
| 32025Y06342 | ESRB Recommendation ESRB/2025/9 on third-country multi-issuer stablecoin schemes (25 Sep 2025) |

Each act resolves at `https://eur-lex.europa.eu/legal-content/EN/TXT/?uri=CELEX:<celex>`.

EBA guidelines and RTS status, from the EBA MiCA page at https://www.eba.europa.eu/regulation-and-policy/asset-referenced-and-e-money-tokens-mica **[R]**
- **Final guidelines:** redemption plans (final, awaiting translation), recovery plans, liquidity stress testing, internal governance for ART issuers, supervisory templates, and the ESAs Art. 97(1) classification-test templates. There are also joint EBA/ESMA suitability guidelines for management body members and for qualifying-holding shareholders.
- **RTS still at the "final draft submitted to EC" stage:** highly liquid financial instruments in the reserve of assets; conflicts of interest for ART issuers (an EC-amended version is now in the OJ as 2025/1141); and use of non-EU-currency ARTs and EMTs as a means of exchange.
- The RTS on liquidity requirements of the reserve of assets is shown as adopted. EBA issued an Opinion on the EC's amendments to it on 10 Oct 2025.
- **Opinions:**
  - PSD2/MiCA interplay for CASPs handling EMTs (10 Jun 2025).
  - End of the no-action-letter transition period (12 Feb 2026): https://www.eba.europa.eu/sites/default/files/2026-02/3b8b6f18-ca26-4ce1-83eb-d060276f3301/Opinion%20on%20the%20end%20of%20the%20NAL%20transition%20period.pdf
- **Reports:** EMTs and stablecoins in DeFi (25 Nov 2026).
- **MoU:** an EBA–NYDFS MoU on stablecoin supervision (2 Jun 2026).

ESMA **[R]**
- MiCA hub: https://www.esma.europa.eu/esmas-activities/digital-finance-and-innovation/markets-crypto-assets-regulation-mica
- The interim MiCA register is published as weekly CSVs, last updated 18 Nov 2026. The EMT issuers file is `.../2024-12/EMTWP.csv`, ART issuers is `ARTZZ.csv`, CASPs is `CASPS.csv` and non-compliant entities is `NCASP.csv`. A field dictionary is published alongside.
- ESMA Opinion on services involving non-MiCA-compliant ARTs and EMTs (Oct 2026): https://www.esma.europa.eu/sites/default/files/2026-10/ESMA75-113276571-1742_Opinion_on_the_provision_of_crypto_asset_services_in_relation_to_non-MiCA-compliant_asset-referenced_tokens_and_e-money_tokens.pdf
- Earlier ESMA statement on non-compliant stablecoins (Jan 2025): https://www.esma.europa.eu/sites/default/files/2025-01/ESMA75-223375936-6099_Statement_on_stablecoins.pdf

**Format and language**
- The OJ is published in all 24 EU languages, and English is an official version.
- Formats are HTML and PDF on EUR-Lex, plus XHTML, Formex XML and RDF metadata via Cellar.
- EBA and ESMA guidelines are PDFs published in English first. Translations follow, and the comply-or-explain clock starts from the translations.

**Machine-friendly feeds**
- **Cellar SPARQL endpoint** `https://publications.europa.eu/webapi/rdf/sparql` works and needs no key. **[V]** It was used to list the acts based on MiCA (`cdm:resource_legal_based_on_resource_legal`) and the newer documents that cite or amend it.
- **Cellar content negotiation** for full text works. **[V]**
- **EUR-Lex website:** `eur-lex.europa.eu` returned an AWS WAF JavaScript challenge (HTTP 202, `x-amzn-waf-action: challenge`) to curl and to the fetch tool. **[V]** Do not scrape EUR-Lex HTML; use Cellar.
- **EUR-Lex RSS** (saved-search alerts) exists but was not tested. **[U]**
- **EBA:** a news RSS feed at `https://www.eba.europa.eu/news-press/news/rss.xml` and email alerts. **[R]**
- **ESMA:** the MiCA page links no RSS or API. The register comes as CSV only. **[R]**

**Pending changes to watch**
- **MiCA review:** the Commission consultation ran from 20 May 2026 to 31 Aug 2026 ([EC news](https://finance.ec.europa.eu/news/commission-seeks-feedback-functioning-eu-crypto-assets-rules-2026-05-20_en), [targeted consultation PDF](https://finance.ec.europa.eu/document/download/62be7015-f066-4fac-b74e-71bacdbcc9f5_en?filename=2026-mica-review-targeted-consultation-document_en.pdf)). EBA responded on 24 Sep 2026, flagging third-country multi-issuer schemes, reserve rules and redemption timeframes ([PDF](https://eba.europa.eu/sites/default/files/2026-09/12cb4f01-0d51-46bf-a561-165ac486698f/EBA%20response%20to%20EC%20targeted%20consultation%20on%20MiCA%20review.pdf)). ESMA responded on 30 Sep 2026 ([PDF](https://www.esma.europa.eu/sites/default/files/2026-09/ESMA75-113276571-1721_Response_to_the_EC_consultation_MiCA_regulation_review.pdf)). **[R]** No legislative proposal has been found yet. **[U]**
- **PSD3/PSR:** Council first-reading positions dated 29 Oct 2026 amend MiCA: Position (EU) No 13/2026, CELEX 52026AG0013(01), and No 14/2026, CELEX 52026AG0014(01). **[V]** (metadata only, via SPARQL) Parliament's second reading and the OJ publication are still pending. The exact MiCA amendments have not been read. **[U]**
- **Market-integration and supervision package** (COM, 4 Dec 2025; ECB Opinion CON/2026/13). It cites MiCA. **[V]** (metadata) The extent of any MiCA change, such as moving CASP supervision to ESMA, has not been verified. **[U]**
- **EBA consultation EBA/CP/2026/10** (26 Jun 2026) on a methodology for setting fines under MiCA: https://www.eba.europa.eu/sites/default/files/2026-06/2b552586-bdf3-4faf-b1b3-136c4550f625/Consultation%20Paper%20on%20methodology%20for%20setting%20fines%20under%20MiCA.pdf **[R]**
- The RTS on highly liquid financial instruments in the reserve of assets is still awaiting EC adoption. **[R]**

---

## 2. United States: federal (GENIUS Act) and key states (NYDFS)

**Framework and regulators**
- Guiding and Establishing National Innovation for U.S. Stablecoins Act (GENIUS Act), **Public Law 119-27**, 139 Stat. 419 (S. 1582), approved **18 July 2025**, codified at 12 U.S.C. 5901 et seq. **[V]** (govinfo text)
- The "primary Federal payment stablecoin regulators" are the OCC, FDIC, Federal Reserve Board and NCUA. Treasury (Departmental Offices, FinCEN and OFAC) issues rules on AML/sanctions, foreign comparability and state-regime principles. A Stablecoin Certification Review Committee reviews state certifications.

**Legal status: enacted, not yet effective** **[V]**
- Effective on the earlier of (1) 18 months after enactment, which is **18 January 2027**, or (2) 120 days after the primary regulators issue final implementing regulations (Effective Date section).
- The OCC bulletin states the effective date as 18 January 2027. **[R]**
- Under Sec. 3(b), the prohibition on digital asset service providers offering non-permitted payment stablecoins starts **3 years after enactment**, which is 18 July 2028 by calculation. **[V]**
- The statutory one-year rulemaking deadline (18 July 2026) passed without all final rules. This is reported by secondary sources and is consistent with the Federal Register record below.

**Primary sources**
- Statute (govinfo): https://www.govinfo.gov/link/plaw/119/public/27?link-type=html (PDF and USLM XML also on govinfo). The congress.gov bill page returned HTTP 403 to automated fetches.

Implementing rulemakings from the Federal Register API, query `"GENIUS Act"`, 46 documents. **[V]**

| Date | Agency | Doc | Status | URL |
|---|---|---|---|---|
| 2025-09-19 / 2025-10-01 | Treasury | GENIUS Act Implementation (ANPRM-type) | Proposed | https://www.federalregister.gov/documents/2025/09/19/2025-18226/genius-act-implementation |
| 2025-12-19 | FDIC | Approval requirements for IDI subsidiaries issuing payment stablecoins | Proposed (comment period extended 2026-02-11) | https://www.federalregister.gov/documents/2025/12/19/2025-23510/approval-requirements-for-issuance-of-payment-stablecoins-by-subsidiaries-of-fdic-supervised-insured |
| 2026-02-12 | NCUA | Investments in and licensing of PPSIs | Proposed | https://www.federalregister.gov/documents/2026/02/12/2026-02868/investments-in-and-licensing-of-permitted-payment-stablecoins-issuers |
| 2026-03-02 | OCC | GENIUS Act implementation for OCC-jurisdiction issuers (91 FR 10202) | Proposed, superseded by the final rule | https://www.federalregister.gov/documents/2026/03/02/2026-04089/implementing-the-guiding-and-establishing-national-innovation-for-us-stablecoins-act-for-the |
| 2026-04-03 | Treasury | Broad-based principles for state-level regimes | Proposed | https://www.federalregister.gov/documents/2026/04/03/2026-06489/genius-act-broad-based-principles-for-determining-whether-a-state-level-regulatory-regime-is |
| 2026-04-10 | FDIC | Requirements and standards for FDIC-supervised PPSIs (91 FR 18534) | Proposed | https://www.federalregister.gov/documents/2026/04/10/2026-06974/genius-act-requirements-and-standards-for-fdic-supervised-permitted-payment-stablecoin-issuers-and |
| 2026-04-10 | FinCEN / OFAC | PPSI AML/CFT and sanctions compliance programs | Proposed | https://www.federalregister.gov/documents/2026/04/10/2026-06963/permitted-payment-stablecoin-issuer-anti-money-launderingcountering-the-financing-of-terrorism |
| 2026-05-18 | NCUA | GENIUS Act implementation for NCUA issuers | Proposed | https://www.federalregister.gov/documents/2026/05/18/2026-09915/implementing-the-guiding-and-establishing-national-innovation-for-us-stablecoins-act-for-the |
| 2026-06-05 | FDIC | BSA and sanctions standards for FDIC PPSIs | Proposed | https://www.federalregister.gov/documents/2026/06/05/2026-11342/bank-secrecy-act-and-sanctions-compliance-standards-for-fdic-supervised-permitted-payment-stablecoin |
| 2026-06-22 | FinCEN | PPSI Customer Identification Program | Proposed | https://www.federalregister.gov/documents/2026/06/22/2026-12460/permitted-payment-stablecoin-issuer-customer-identification-program |
| 2026-06-24 | OCC | PPSI AML/CFT and sanctions | Proposed | https://www.federalregister.gov/documents/2026/06/24/2026-12692/permitted-payment-stablecoin-issuer-anti-money-launderingcountering-the-financing-of-terrorism-and |
| 2026-08-18 | Treasury | Payment stablecoin issuance, offer and sale (Sec. 3) | Proposed; comments closed 2026-10-19 | https://www.federalregister.gov/documents/2026/08/18/2026-16796/genius-act-regulations-on-payment-stablecoin-issuance-offer-and-sale |
| 2026-09-29 | Federal Reserve | Board responsibilities under the GENIUS Act, plus a separate application-procedures NPRM | Proposed; comments close 2026-11-30 | https://www.federalregister.gov/documents/2026/09/29/2026-19860/implementing-the-federal-reserve-boards-responsibilities-under-the-genius-act |
| 2026-09-30 | Treasury | Forms and procedures for review of state certifications by the Stablecoin Certification Review Committee | **Rule** (effective 2026-09-30; comments to 2026-11-30) | https://www.federalregister.gov/documents/2026/09/30/2026-19966/forms-and-procedures-for-review-of-state-certifications-by-the-stablecoin-certification-review |
| 2026-10-23 | OCC | **Final rule**: new 12 CFR Part 15, with amendments to Parts 3, 6, 8 and 19. Covers everything except BSA/AML/OFAC | **Final, effective 2027-01-18** | https://www.federalregister.gov/documents/2026/10/23/2026-21706/implementing-the-guiding-and-establishing-national-innovation-for-us-stablecoins-act-for-the |

OCC Bulletin 2026-50 (21 Oct 2026) is at https://www.occ.gov/news-issuances/bulletins/2026/bulletin-2026-50.html. **[R]**

**Format and language:** English. The Federal Register is available as HTML, PDF and full-text XML (federalregister.gov and govinfo). The CFR is in the eCFR (HTML and XML). Statutes are on govinfo as PDF, HTML and USLM XML.

**Machine-friendly feeds**
- **Federal Register API v1:** `https://www.federalregister.gov/api/v1/documents.json?conditions[term]=...` works with no key and returns JSON with type, agency, effective date and comment dates. **[V]** Per-agency and per-search RSS also exists. **[U]** (not tested)
- **govinfo API:** requires an api.data.gov key. **[U]** (not tested)
- **eCFR API:** exists. **[U]** (not tested)

**New York (NYDFS)**
- **In force:** the June 8, 2022 Industry Letter, "Guidance on the Issuance of U.S. Dollar-Backed Stablecoins". **[R]** It is cited in the NYDFS Regulatory Impact Statement.
- **Proposed:** a new **23 NYCRR Part 202** to align with the GENIUS Act and support state certification.
  - Press release, 9 Jun 2026: https://www.dfs.ny.gov/reports_and_publications/press_releases/pr20260609
  - Proposal page: https://www.dfs.ny.gov/industry-guidance/regulations/proposed-fs/rp-fs-23nycrr-202-sapa
  - Text: https://www.dfs.ny.gov/system/files/documents/2026/07/rp-fs-23nycrr202-text.pdf
  - Timing: a 10-day pre-proposal comment period was followed by 60 days after State Register publication. Per the press release, the final rule is to take effect with the GENIUS Act, with a one-year transition for existing issuers. It would withdraw the 2022 letter once effective. **[R]**
  - Final adoption: **[U]**
- **Format and feeds:** English, HTML and PDF. NYDFS has no known API. The State Register is published weekly in PDF.
- Other states' regimes and their certification status under Treasury's state-regime rules: **[U]** (not researched).

**Pending to watch**
- OCC final rule effective 18 Jan 2027.
- Final rules from FDIC, Fed, NCUA, Treasury Sec. 3 and FinCEN/OFAC AML are pending as of this date. **[U]**
- Treasury's state "substantially similar" principles are proposed, not final.
- NYDFS Part 202 adoption.
- The FinCEN CDD NPRM (2026-11-19) is general, and its GENIUS relevance has not been read. **[U]**

---

## 3. United Kingdom: FSMA cryptoasset regime (HMT, FCA and Bank of England)

**Framework and regulators**
- HM Treasury made the **Financial Services and Markets Act 2000 (Cryptoassets) Regulations 2026, SI 2026/102**, on **4 Feb 2026**. **[V]** It creates the regulated activity of issuing a qualifying stablecoin in the UK (new RAO Art. 9M) and defines a "qualifying stablecoin" (RAO Art. 88G).
- The **Cryptoassets (Miscellaneous Amendments) Regulations 2026, SI 2026/1219**, were made on **18 Nov 2026**. **[V]** They bring forward regs 43, 46 and 47 of SI 2026/102 (backing assets are not a CIS or AIF; stablecoins are not e-money). They also amend the issuing and offering perimeter, with regs 2 and 3 applying from 25 Oct 2027.
- The **FCA** regulates conduct and prudential matters for non-systemic issuers. The **Bank of England** regulates systemic sterling stablecoins, with the FCA, under the Banking Act 2009 Part 5 regime, which HMT recognition triggers.

**Legal status: made, not yet fully in force** **[V]**
- SI 2026/102 reg 1(2): the full commencement day is **25 October 2027**. Under reg 1(3), the provisions enabling FCA rule-making and applications took effect 21 days after it was made.
- The FCA authorisation gateway opened **30 Sep 2026**, and the application window runs to **28 Feb 2027** ([press release](https://www.fca.org.uk/news/press-releases/fca-opens-gateway-regulated-crypto)). **[R]**

**Primary sources**
- SI 2026/102: https://www.legislation.gov.uk/uksi/2026/102 (XML at `/uksi/2026/102/made/data.xml`) **[V]**
- SI 2026/1219: https://www.legislation.gov.uk/uksi/2026/1219 **[V]**
- FCA policy statements (30 Jun 2026), listed at https://www.fca.org.uk/publications/policy-statements/cryptoasset-regime **[R]**:
  - **PS26/10 Stablecoin issuance:** https://www.fca.org.uk/publication/policy/ps26-10.pdf. Covers issuance, backing assets, redemption, safeguarding and disclosure. The interest ban is kept.
  - PS26/11 Regulated cryptoasset activities, including CASS 17 custody. Qualifying stablecoin issuers are not subject to CASS 7.
  - PS26/12 Prudential (CRYPTOPRU). The K-SII coefficient was cut from 2% to 1%.
  - PS26/13 Application of the FCA Handbook.
  - PS26/9 A&D and MARC.
- Bank of England, systemic stablecoins **[R]**:
  - Policy statement and draft Code of Practice (Jun 2026): https://www.bankofengland.co.uk/paper/2026/ps/sterling-denominated-systemic-stablecoin
  - Draft code: https://www.bankofengland.co.uk/-/media/boe/files/paper/2026/draft-code-of-practice-for-sterling-denominated-stablecoin-issuer.pdf
  - The consultation closed 22 Sep 2026. Holding limits were dropped in favour of a temporary issuance guardrail, initially £40bn per coin. The backing-asset cap on gilts rose to 70%.
  - BoE/FCA joint approach: https://www.bankofengland.co.uk/paper/2026/boe-and-fcas-approach-to-joint-regulation-of-systemic-stablecoin-issuers

**Format and language:** English. legislation.gov.uk serves HTML, PDF and XML (CLML) with Atom feeds. FCA policy statements are PDFs, and the PS26/10 PDF was **encrypted (AES-128)**, which blocked text extraction by the fetch tool. **[V]** The FCA Handbook is HTML at handbook.fca.org.uk. BoE documents are HTML and PDF.

**Machine-friendly feeds**
- legislation.gov.uk has an XML/Atom data API that works. **[V]**
- The FCA has no public API. The FCA Handbook has "Handbook Notices", and the FCA offers email alerts and RSS. **[U]** (RSS not tested)
- The BoE has RSS feeds. **[U]**

**Pending to watch**
- FCA consultations on DeFi, DLT operational resilience, Financial Crime Guide updates, and how FCA rules apply to HMT-recognised systemic issuers. **[R]**
- The final BoE Code of Practice. **[U]**
- Regime go-live on 25 Oct 2027.

---

## 4. United Arab Emirates (four regulators)

### 4a. CBUAE: Payment Token Services Regulation (onshore, federal)
- **Framework:** CBUAE Circular No. 2/2024, the Payment Token Services Regulation (PTSR). **[R]**
  - It covers payment token issuance, conversion, and custody and transfer.
  - Dirham Payment Tokens may be issued only by licensed Dirham Payment Token Issuers.
  - Algorithmic stablecoins and privacy tokens are prohibited UAE-wide.
  - Reserves are held as cash in escrow at a UAE bank, with redemption at par.
- **Status:** In force since 2024 with a one-year transition. The exact dates conflict across sources: issued 7 or 14 June 2024, effective 21 or 31 August 2024, transition ended June or July 2025. **[U]**
- **New CBUAE law:** Federal Decree-Law No. 6 of 2025 was reported as effective 16 Sep 2025, with a one-year transition to 16 Sep 2026. It brings virtual-asset payment services under CBUAE authorisation. These dates come from law-firm summaries only. **[U]** The official text was not reviewed.
- **Primary source:** CBUAE Rulebook, https://rulebook.centralbank.ae/en/rulebook/payment-token-services-regulation. It returned HTTP 403 to automated fetches. A Thomson Reuters-hosted mirror exists (cbuae.thomsonreuters.com).
- **Format:** HTML rulebook in English and Arabic, with PDF per circular. There is no known API or RSS. **[U]**

### 4b. VARA (Dubai mainland and free zones except DIFC)
- **Framework:** the Virtual Asset Issuance Rulebook, Annex 1 "Fiat-Referenced Virtual Assets (FRVA) Issuance Rules", under the Virtual Assets and Related Activities Regulations 2023. **[R]**
  - FRVA issuance is a Category 1 licensed activity, and each FRVA needs VARA approval.
  - Reserves must be at least 100%, held in cash, cash equivalents or short-dated government instruments.
  - Redemption at par within one working day, with no fees.
  - Monthly independent reserve audits and monthly public disclosure.
  - Minimum capital of AED 1.5m plus 2% of supply.
  - Dirham-referenced tokens are left to the CBUAE.
- **Status:** In force. The latest download file seen is `VARA_EN_293_VER20250619.pdf`, which suggests a 19 Jun 2025 version. Whether a 2026 version exists: **[U]**
- **Primary source:** https://rulebooks.vara.ae/entiresection/293
- **Format:** HTML rulebook (Thomson Reuters-style platform) plus versioned PDFs in English and Arabic. It has a "View Updates" feature but no known API. **[U]**

### 4c. ADGM FSRA (Abu Dhabi Global Market)
- **Framework:** a Fiat-Referenced Token (FRT) issuance framework introduced after CP No. 7 of 2024, plus amendments finalised **31 Oct 2025** (after CP No. 9 of 2025) and **effective 1 Jan 2026**. **[R]** ([announcement](https://www.adgm.com/media/announcements/adgm-fsra-finalises-regulatory-framework-for-regulated-activities-involving-fiat-referenced-tokens))
  - FRT issuance is a distinct regulated activity.
  - The FSRA must "accept" an FRT before authorised persons may use it.
  - Algorithmic stablecoins are barred.
- **Primary sources:**
  - ADGM rulebook: https://en.adgm.thomsonreuters.com/rulebook/stablecoins-1
  - CP 7/2024: https://assets.adgm.com/download/assets/Consultation+Paper+No+7+of+2024+FRTs.pdf/27ebc62a799b11efab829eb76e66b43a
- The exact chapters (COBS Chapter 17 or 19A) were not verified. **[U]** The FSRA has said it will issue further guidance. **[R]**
- **Format:** HTML rulebook on the Thomson Reuters platform plus PDFs, in English.

### 4d. DFSA (Dubai International Financial Centre)
- **Framework:** the Crypto Token regime in the GEN and COB modules, plus a Policy Statement on Fiat Crypto Tokens: https://dfsaen.thomsonreuters.com/rulebook/policy-statement-fiat-crypto-tokens. Tokens assessed as suitable include **USDC, EURC and RLUSD**. **[R]**
- **Status:** Updated rules were issued **15 Dec 2025** and became **effective 12 Jan 2026**. Firms now assess suitability for general tokens themselves, but fiat crypto tokens remain subject to DFSA determination. **[R]** (from dfsa.ae search snippets; the dfsa.ae news page returned HTTP 403)
- **Format:** HTML rulebook on the Thomson Reuters platform plus PDFs, in English.

---

## 5. Hong Kong: Stablecoins Ordinance (Cap. 656), HKMA

- **Framework:** the Stablecoins Ordinance (Cap. 656). Issuing fiat-referenced stablecoins is a licensed activity under the HKMA. **[R]**
- **Status: in force since 1 August 2025.** **[R]** ([HKMA regime page](https://www.hkma.gov.hk/eng/key-functions/international-financial-centre/stablecoin-issuers/))
  - The bill passed on 21 May 2025.
  - 36 applications were received by 30 Sep 2025.
  - The **first licences were granted 10 Apr 2026** to Anchorpoint Financial Ltd and HSBC ([press release](https://www.hkma.gov.hk/eng/news-and-media/press-releases/2026/04/20260410-4/)).
  - Whether either licensee has launched a coin: **[U]**
  - Statutory transitional provisions for pre-existing issuers: **[U]**
- **Primary sources:**
  - Ordinance: https://www.elegislation.gov.hk/hk/cap656
  - Explanatory Note on Licensing: https://www.hkma.gov.hk/media/eng/doc/key-functions/ifc/stablecoin-issuers/Explanatory_Notes_on_Licensing_of_Stablecoin_Issuers_eng.pdf
  - Guideline on Supervision of Licensed Stablecoin Issuers: https://www.hkma.gov.hk/media/eng/doc/key-functions/ifc/stablecoin-issuers/Guideline_on_supervision_of_licensed_stablecoin_issuers_eng.pdf
  - AML/CFT Guideline for Licensed Stablecoin Issuers: https://www.hkma.gov.hk/media/eng/doc/key-functions/banking-stability/aml-cft/Guideline_on_Anti-Money_Laundering_and_Counter-Financing_of_Terrorism_For_Licensed_Stablecoin_Issuers_eng.pdf
  - Register: https://www.hkma.gov.hk/eng/regulatory-resources/registers/register-of-licensed-stablecoin-issuers/
- **Format:** Bilingual, with English and Chinese equally authentic. e-Legislation serves HTML and PDF. Bulk XML via HK open data: **[U]**. HKMA guidelines are PDFs.
- **Feeds:** HKMA press-release RSS: **[U]** (not tested).
- **Pending:** further licensing rounds. The HKMA says it has "no definitive inclination" on timing. **[R]**

---

## 6. Singapore: MAS Single-Currency Stablecoin (SCS) framework

- **Framework:** the MAS-SCS framework, announced 15 Aug 2023 in a consultation response after the 26 Oct 2022 consultation. **[R]**
- **Status:** The 2023 framework has **not yet been legislated.**
  - MAS consulted on **amendments to the Payment Services Act 2019** from 1 Sep 2026 to 16 Oct 2026 ([media release](https://www.mas.gov.sg/news/media-releases/2026/mas-consults-on-legislative-amendments-to-implement-stablecoin-regulatory-framework)). **[R]**
  - The amendments would create a new "stablecoin issuance" licence for single-currency stablecoins pegged to SGD or a G10 currency.
  - Only licensed issuers could use the "MAS-regulated stablecoin" label.
  - Interest would be prohibited, and stress testing and recovery or wind-down plans required.
  - Joint SG and foreign issuance would be allowed, and a limited number of foreign stablecoins could be recognised for wholesale use.
  - A new Part 2A would cover systemic stablecoins.
  - Subsidiary legislation will be consulted on later. The bill date and commencement date: **[U]**
- **Primary sources:**
  - Consultation page: https://www.mas.gov.sg/publications/consultations/2026/consultation-on-proposed-amendments-to-the-payment-services-act-for-stablecoin-regulation
  - Consultation paper: https://www.mas.gov.sg/-/media/mas-media-library/publications/consultations/pd/2026/sept-2026_consultation-paper-on-proposed-amendments-to-ps-act-for-stablecoins-regulation/consultation-paper-on-proposed-amendments-to-ps-act-for-stablecoins-regulation_vfinal.pdf
  - Consolidated draft PS Act amendments (Annex C): `.../annex-c_consolidated-ps-act-amendment_vfinal.pdf`
  - PS Act 2019: https://www.mas.gov.sg/regulation/acts/payment-services-act. The official consolidated text is on Singapore Statutes Online (sso.agc.gov.sg).
- **Format:** English, as HTML and PDF.
- **Feeds:** MAS RSS or API: **[U]**

---

## 7. Japan: Payment Services Act (資金決済に関する法律, Act No. 59 of 2009), FSA

- **Framework:** "Electronic payment instruments" (電子決済手段) under the PSA. **[R]**
  - The 2022 amendment was promulgated 10 Jun 2022 and **took effect 1 Jun 2023**.
  - Only banks, funds-transfer service providers and trust companies may issue digital-money-type stablecoins, which must be redeemable at par.
  - The amendment also created registered Electronic Payment Instrument Exchange Service Providers.
- **2025 amendment:** Act No. 66 of 2025 (令和7年法律第66号), promulgated 13 Jun 2025, **effective 1 Jun 2026**. **[V]** (e-Gov revision history and FSA notice)
  - Domestic asset-holding orders.
  - Specified trust beneficial-interest stablecoins may invest part of their reserves in government bonds and term deposits.
  - A new electronic-payment-instrument and crypto-asset service intermediary business.
  - Cabinet and Cabinet Office Orders were promulgated 22 May 2026: https://www.fsa.go.jp/news/r7/sonota/20260522/20260522.html
  - A Cabinet Office Order of 19 May 2026 expanded which foreign trust beneficial interests count as electronic payment instruments.
- **2026 amendment:** Act No. 64 of 2026 (令和八年法律第六十四号), which amends the FIEA and PSA. It moves crypto-asset trading rules mainly to the FIEA. **[V]** (e-Gov)
  - Promulgated 23 Jul 2026, with partial enforcement on 23 Jul 2026 and 12 Aug 2026.
  - Further tranches are dated 1 Apr 2027 and 2027-07-22. The July date is the statutory outside date: "within one year of promulgation, date set by Cabinet Order".
  - The final tranche is dated 2028-01-01.
  - Which tranche affects electronic payment instruments: **[U]**
  - Diet explanatory materials: https://www.fsa.go.jp/common/diet/221/02/03.pdf
- **Primary sources:**
  - PSA on e-Gov: https://laws.e-gov.go.jp/law/421AC0000000059
  - FSA English pages are machine-translated or summary only.
- **Format:** Japanese is authoritative. The Japanese Law Translation database has unofficial English versions that are often out of date. FSA notices are HTML plus PDF attachments, many per notice.
- **Feeds:** **e-Gov Laws API v2** (`https://laws.e-gov.go.jp/api/2/...`) works with no key and returns JSON with revision history, including scheduled enforcement dates. **[V]** The FSA has RSS for "What's New". **[U]**
- **Pending:** a Cabinet Order fixing commencement for the remaining tranches of Act No. 64 of 2026. FSA working groups continue (for example the digital_2026 study group papers of Oct and Nov 2026). **[R]**

---

## 8. Switzerland: FINMA and the Federal Council (SIF)

- **Current framework:** There is no stablecoin-specific statute. Issuers fall under banking law, where holder claims are deposits, unless a bank default guarantee applies, and under AMLA. **[R]**
  - FINMA Guidance 06/2024 on stablecoins (26 Jul 2024) sets minimum conditions for default guarantees and covers AML risks: https://www.finma.ch/en/news/2024/07/20240726-m-am-06-24-stablecoins/
  - The 2019 FINMA supplement on stablecoins in the ICO guidelines is referenced but was not read. **[U]**
- **Draft legislation:** On 22 Oct 2025 the Federal Council opened consultation on amending the **Financial Institutions Act (FinIA)**. The consultation closed **6 Feb 2026** ([EFD release](https://www.efd.admin.ch/en/newnsb/x4TMWQ1SWofNoFx7XyHhY), [SIF fact sheet](https://www.sif.admin.ch/dam/en/sd-web/dUviLBIEgTjT/Faktenblatt%20Stablecoins%20EN.pdf)). **[R]**
  - It would create a new "payment instrument institution" licence that replaces the fintech licence. Only these institutions could issue "stable crypto-based payment instruments" pegged to a single currency, and issuers must publish a white paper.
  - It would also create a "crypto-institution" licence that covers foreign-issued stablecoins.
  - A dispatch to Parliament was planned for **H2 2026 at the earliest**. Whether it has been adopted: **[U]**
- **Status:** draft or consultation.
- **Format:** German, French and Italian are authoritative. English is a courtesy translation. Fedlex serves HTML, PDF-A and XML (Akoma Ntoso), with a Fedlex SPARQL endpoint. **[U]** (not tested) FINMA publishes PDFs.

---

## 9. Bermuda: BMA

- **Framework:** the Digital Asset Business Act 2018 (DABA). The BMA guidance on **Single Currency Pegged Stablecoins (SCPS)** for licensed issuers covers backing assets valued daily, credit quality and redemption. **[R]**
  - Guidance (Dec 2024 file): https://cdn.bma.bm/documents/2024-12-02-16-55-46-Digital-Asset-Business--Single-Currency-Pegged-Stablecoins-SCPS-Guidance.pdf
- **Status:** In force under DABA. The guidance status and effective date beyond that: **[U]**
- **Pending:**
  - Consultation on a Guidance Note on the use of recognised stablecoins in insurance, ILS and fund structures. Comments were due 30 Sep 2026: https://www.bma.bm/viewPDF/documents/2026-07-20-14-17-17-Consultation-Paper---GN-on-the-Use-of-Recognised-Stablecoins-within-Bermuda-Insurance-Insurance-linked-Securities-and-Investment-Fund-Structures.pdf
  - Proposed Payment Services Act. The Nov 2025 stakeholder letter says DABA-licensed issuers would not need a separate PSA licence. **[R]**
- **Format:** English PDFs. bma.bm returned HTTP 403 to automated fetches, and the cdn.bma.bm PDFs are reachable. The laws are at bermudalaws.bm. No API is known.

---

## 10. Brazil: Banco Central do Brasil (BCB)

- **Framework:** The Virtual Assets Law, Lei 14.478/2022, plus BCB resolutions of 10 Nov 2025, published in the DOU on 11 Nov 2025. **[V]** (BCB normativos API)
  - **Resolução BCB 519:** authorisation of virtual-asset service providers (SPSAVs).
  - **Resolução BCB 520:** constitution and operation of SPSAVs. It defines "ativo virtual referenciado em moeda fiduciária (stablecoin)" and limits reserve assets to fiat and the issuing government's public bonds.
  - **Resolução BCB 521:** amends the FX rules (Res. BCB 277–279/2022). Buying, selling or exchanging fiat-referenced virtual assets, and certain transfers to or from self-custodied wallets, are brought into the FX framework.
- **Status:** In force since **2 Feb 2026**. Some provisions of Res. 521 apply from **4 May 2026**. **[V]**
- **Scope note:** These are CASP and FX rules that treat stablecoins. A dedicated *issuer* licensing regime was not found. **[U]**
- **Primary sources:**
  - Resolutions in the BCB normativos search: https://www.bcb.gov.br/estabilidadefinanceira/buscanormas
  - JSON endpoint: `https://www.bcb.gov.br/api/conteudo/app/normativos/exibenormativo?p1=Resolução BCB&p2=520` works. **[V]** It is undocumented, so treat it as unstable.
- **Pending:** A board vote of Aug 2026 proposed a 24-hour hold on virtual-asset transfers, including stablecoins, from 1 Jan 2027. Final text: **[U]** Prudential classification of SPSAVs as Type 3 (Voto 82/2026). **[R]**
- **Format:** Portuguese only, which is authoritative. The DOU is official. The BCB serves HTML and JSON.

---

## 11. Other jurisdictions with dedicated stablecoin frameworks (brief)

- **Canada: Stablecoin Act**, S.C. 2026, c. 3, s. 600, assented **26 Mar 2026** (Bill C-15). **Not in force**: it commences on a date fixed by order in council (s. 97). The Bank of Canada is the regulator. Amendments in S.C. 2026, c. 22 are also not in force. **[V]**
  - Text: https://laws-lois.justice.gc.ca/eng/acts/S-15.9/FullText.html (HTML, XML and PDF; English and French).
  - Policy page: https://www.canada.ca/en/department-finance/programs/financial-sector-policy/canadas-stablecoin-framework.html. It expects the framework in force in 2027. **[R]**
- **Bahrain: CBB Rulebook Vol. 6, Stablecoin Issuance and Offering (SIO) Module**, first issued July 2025. It covers single-currency stablecoins backed by BHD, USD or other approved currencies, with minimum capital of BHD 250,000. **[R]**
  - Module: https://cbben.thomsonreuters.com/sites/default/files/net_file_store/Vol_6_SIO_July_2025.pdf
- **Australia:** The Corporations Amendment (Digital Assets Framework) Act 2026 received assent 8 Apr 2026 and commences 9 Apr 2027. It covers platforms, not stablecoins. Stablecoins are to be regulated as tokenised stored-value facilities under separate payments legislation, which has not been confirmed as introduced. **[R]**
  - Act: https://www.legislation.gov.au/C2026A00038/latest/text
- **South Korea:** a won-stablecoin and digital-asset framework law is under discussion. Passage was not confirmed. **[U]**

---

## 12. Summary table

| Jurisdiction | Framework | Status | Effective date | Primary source URL |
|---|---|---|---|---|
| EU | MiCA Titles III/IV, plus EBA/ESMA RTS, ITS and GL | In force | 30 Jun 2024 (Titles III/IV); 30 Dec 2024 (rest) | https://eur-lex.europa.eu/eli/reg/2023/1114/oj/eng |
| US (federal) | GENIUS Act (P.L. 119-27), plus agency rules | Enacted; not effective; OCC final, others proposed | 18 Jan 2027 (statutory outside date) | https://www.govinfo.gov/link/plaw/119/public/27?link-type=html |
| US (NY) | NYDFS 2022 USD-stablecoin guidance; proposed 23 NYCRR 202 | Guidance in force; regulation proposed | 2022 guidance in force; Part 202 tied to GENIUS effective date | https://www.dfs.ny.gov/industry-guidance/regulations/proposed-fs/rp-fs-23nycrr-202-sapa |
| UK | FSMA (Cryptoassets) Regs 2026 (SI 2026/102); FCA PS26/10; BoE systemic regime | Made and final rules published; not yet in force; BoE code in draft | 25 Oct 2027 | https://www.legislation.gov.uk/uksi/2026/102 |
| UAE (federal) | CBUAE PTSR (Circular 2/2024); Decree-Law 6/2025 | In force | 2024 (exact date conflicting) | https://rulebook.centralbank.ae/en/rulebook/payment-token-services-regulation |
| UAE (Dubai) | VARA Issuance Rulebook, FRVA Rules | In force | Version seen dated 19 Jun 2025 | https://rulebooks.vara.ae/entiresection/293 |
| UAE (ADGM) | FSRA FRT framework | In force | Amendments effective 1 Jan 2026 | https://en.adgm.thomsonreuters.com/rulebook/stablecoins-1 |
| UAE (DIFC) | DFSA Crypto Token regime; Fiat Crypto Token policy | In force | Updated rules effective 12 Jan 2026 | https://dfsaen.thomsonreuters.com/rulebook/policy-statement-fiat-crypto-tokens |
| Hong Kong | Stablecoins Ordinance (Cap. 656) | In force; 2 licensees | 1 Aug 2025 | https://www.elegislation.gov.hk/hk/cap656 |
| Singapore | MAS-SCS framework; PS Act amendments | Framework announced; legislation in consultation (closed 16 Oct 2026) | Unknown | https://www.mas.gov.sg/publications/consultations/2026/consultation-on-proposed-amendments-to-the-payment-services-act-for-stablecoin-regulation |
| Japan | PSA electronic payment instruments; 2025 and 2026 amendments | In force; further tranches pending | 1 Jun 2023; 1 Jun 2026; Act 64/2026 phased to 2028 | https://laws.e-gov.go.jp/law/421AC0000000059 |
| Switzerland | Banking Act/AMLA plus FINMA GN 06/2024; FinIA amendment | Guidance in force; bill in draft | Unknown | https://www.efd.admin.ch/en/newnsb/x4TMWQ1SWofNoFx7XyHhY |
| Bermuda | DABA 2018 plus SCPS guidance | In force; new GN in consultation | Unknown (guidance date unverified) | https://cdn.bma.bm/documents/2024-12-02-16-55-46-Digital-Asset-Business--Single-Currency-Pegged-Stablecoins-SCPS-Guidance.pdf |
| Brazil | Lei 14.478/2022; Res. BCB 519/520/521 | In force | 2 Feb 2026 (part of 521 from 4 May 2026) | https://www.bcb.gov.br/estabilidadefinanceira/buscanormas |
| Canada | Stablecoin Act (S.C. 2026, c. 3, s. 600) | Enacted; not in force | Order in council (expected 2027) | https://laws-lois.justice.gc.ca/eng/acts/S-15.9/FullText.html |
| Bahrain | CBB SIO Module | In force | July 2025 | https://cbben.thomsonreuters.com/sites/default/files/net_file_store/Vol_6_SIO_July_2025.pdf |

---

## 13. Implications for ingestion

**Easy: structured, keyless and verified to work**
- **EU via Cellar:** SPARQL to discover new acts based on, amending or citing 32023R1114, then content negotiation for XHTML or Formex. This should be the backbone for EU tracking. Do not scrape eur-lex.europa.eu, which sits behind a WAF challenge.
- **US Federal Register API:** returns JSON with type, agency, dates and docket. A query for "GENIUS Act" or "payment stablecoin" plus per-agency filters catches proposals and finals. Filter for noise: the term query also returns unrelated hits such as IRS tips rules and NCUA budget items.
- **UK legislation.gov.uk:** CLML XML plus metadata (made date, commencement text). Commencement has to be parsed from the provisions themselves, as reg 1 of SI 2026/102 shows.
- **Japan e-Gov API v2:** JSON revision history with enforcement dates, including future "UnEnforced" tranches. Two caveats: the text is Japanese only, and placeholder outside dates need human interpretation.
- **Canada Justice Laws:** XML per Act with in-force annotations.

**Medium: stable URLs but mostly PDF, no API, or partial blocking**
- **EBA:** guidelines and RTS pages plus an RSS feed. The content is PDFs, and RTS status ("final draft submitted to EC" versus "in OJ") has to be reconciled with Cellar.
- **ESMA:** the MiCA register comes as weekly CSVs (EMT and ART issuer lists are directly useful as reference data). There is no API and no RSS on the page, and file paths stayed fixed even though the content changes.
- **HKMA, MAS and FSA (Japan) notices:** HTML index pages with PDF attachments. They need a scraper and PDF extraction. FSA's English pages are machine translations, so ingest the Japanese originals and record which language each citation comes from.
- **BCB:** an undocumented JSON endpoint returns full resolution text in Portuguese. It is useful but unstable.
- **NYDFS:** PDFs only. Adoption is tracked through the NY State Register (weekly PDF).

**Hard: blocked, encrypted, or held on third-party platforms**
- **FCA:** the PS26/10 PDF is **encrypted**, which defeats naive text extraction. The fca.org.uk site structure also shifts (one guessed URL returned 404). Use the FCA Handbook site for rule text and the PS PDFs for rationale.
- **UAE:** the CBUAE rulebook and dfsa.ae returned **HTTP 403** to automated clients. VARA, ADGM, DFSA and CBB rulebooks all run on the Thomson Reuters rulebook platform: navigable HTML with "entire section" and PDF versions, but no API or change feed. Version detection depends on PDF file-name suffixes such as `VER20250619`.
- **Bermuda:** bma.bm returns 403, while cdn.bma.bm PDFs are reachable.
- **congress.gov:** returns 403. Use govinfo for statutes.
- **Switzerland:** German, French and Italian are authoritative and English is a courtesy translation. Fedlex has structured data, but it was not tested.

**General design notes**
- Store, for each document: jurisdiction, instrument type (statute, regulation, RTS, guideline, guidance, consultation), status, adoption date, effective date or dates, the authoritative language, and the source URL plus a retrieval hash.
- Many regimes have **multiple effective dates** (MiCA Art. 149; GENIUS "earlier of" and the 3-year rule; UK reg 1(3) against the full commencement day; Japan's tranches). Model effective dates per provision, not per document.
- Consultation documents should be ingested but flagged as non-binding. Several key regimes (Singapore, Switzerland, NYDFS Part 202, BoE code, most GENIUS rules) are still at that stage.

---

## 14. Open and uncertain items (not verified)

1. **EU:**
   - Whether the Commission has tabled a MiCA amendment proposal after the 2026 review.
   - The exact MiCA amendments in the PSD3/PSR Council positions of 29 Oct 2026, and the expected adoption date.
   - Whether the Dec 2025 market-integration package amends MiCA supervision.
   - Adoption status of the EBA RTS on highly liquid financial instruments, and of the RTS on non-EU-currency means-of-exchange use.
   - Whether ESMA's interim CSV register has moved to a new IT system.
   - EUR-Lex RSS behaviour.
2. **US:**
   - Whether FDIC, Fed, NCUA, Treasury (Sec. 3, state principles, foreign comparability) or FinCEN/OFAC rules have been finalised after the latest Federal Register entries seen.
   - The OCC final rule's FR page citation.
   - State regimes other than NY, and their certification status.
   - Whether NYDFS Part 202 has been adopted.
   - govinfo and eCFR API behaviour (not tested).
3. **UK:**
   - The final BoE Code of Practice and the HMT systemic-recognition process.
   - FCA RSS feeds.
   - The specific content of the FCA perimeter-guidance policy statement (Sep 2026).
4. **UAE:**
   - The exact PTSR issue, effective and transition dates (sources conflict).
   - The official text and transition of Federal Decree-Law No. 6 of 2025, and whether the CBUAE extended the 16 Sep 2026 deadline.
   - Whether a 2026 VARA rulebook version exists.
   - The ADGM COBS chapter references.
   - The current DFSA fiat-token list (dfsa.ae was blocked).
5. **Hong Kong:**
   - Transitional provisions in Cap. 656.
   - Whether the licensed issuers have launched.
   - The HK e-Legislation XML or API, and HKMA RSS.
6. **Singapore:** bill introduction and commencement dates, subsidiary legislation, and MAS feeds.
7. **Japan:**
   - Which Act No. 64/2026 tranche affects electronic payment instruments.
   - The Cabinet Order date for the tranche with the 2027-07-22 outside date.
   - The official status of English translations.
8. **Switzerland:**
   - Whether the Federal Council adopted the FinIA dispatch in H2 2026.
   - The status of the FINMA 2019 stablecoin supplement.
9. **Bermuda:**
   - The effective date and final status of the SCPS guidance.
   - The status of the Payment Services Act and of the recognised-stablecoin guidance note.
10. **Brazil:**
    - Whether there is any dedicated stablecoin issuer regime.
    - The final rule on the 24-hour transfer hold from 1 Jan 2027.
11. **Others:**
    - South Korea's stablecoin law status.
    - Australia's payments (stored-value facility) bill status.
    - Other jurisdictions not researched, for example Kazakhstan (AIFC), Taiwan, Thailand, Ghana and El Salvador.
