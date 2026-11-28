# Scope is stablecoin rules plus only the provisions they explicitly reference, followed up to two steps

The Library holds stablecoin-specific Instruments in full. From any other law it holds only the individual Provisions that an in-scope Provision explicitly cross-references (Referenced provisions), never the whole law. While answering, the agent follows Cross-references up to two steps. Anything beyond that is reported as a Library gap instead of being guessed. We rejected ingesting whole related laws (AML/CFT, PSD2, banking law) because it would bury the stablecoin rules in retrieval noise and stretch review capacity far beyond the stated non-goals.

## Consequences

Ingestion goes exactly as deep as answering does: Referenced provisions are ingested up to two Cross-reference steps from a stablecoin rule. An Act reference (to a whole Instrument, with no Provision named) brings in only that Instrument's title, identifier and status. Answers that need its text report a Library gap. The PRD's scope rule (§5) only mentions direct references, so on its own it would have made every second-step reference a Library gap.
