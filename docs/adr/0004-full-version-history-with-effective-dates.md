# Keep full version history with effective dates and answer "as of" any date

We keep every Version of every Instrument with its Effective period instead of storing only the current text. Any Question can then be answered as of a past or future date, and an auditor can see which text a past decision relied on. Stablecoin regimes are mid-transition (GENIUS takes effect 18 Jan 2027, and NYDFS Part 202 is tied to it), so "current text only" would answer the most common timing questions wrongly.

Effective periods sit on **Provisions**, not only on Versions. Each Version has a default effective period, and a Provision takes that period unless the text gives it its own dates. We chose this because many regimes give different provisions of one Instrument different Effective dates: MiCA Art. 149, GENIUS Sec. 3(b), UK SI 2026/102 reg 1(3), and Japan's tranches. With version-level dates alone, questions like "Does the GENIUS Sec. 3(b) prohibition apply on 1 Mar 2027?" would get wrong answers.

## Consequences

Ingestion has to read commencement and application clauses and turn them into per-Provision dates. That step can go wrong, so its output is a natural subject for Quality checks and Review. Answers and Citations report the Legal status of the cited Provision, not of the Instrument as a whole.

An Effective date can be **contingent**, and the system never turns it into a fixed date it can't back up. It is stored as the condition text quoted from the source, plus the latest possible date where one is given. Examples are GENIUS's "earlier of" rule, Japan's "date set by Cabinet Order", Canada's "day fixed by order", and translation-triggered EBA guidelines. Answers show such Provisions as *"not yet effective; expected by D unless [condition] occurs earlier"* and cite the effective-date Provision. When the condition is met, the fixed date arrives as a new Version and goes through Review.
