# A Version is identified by its Official identifier and the Fingerprint of its normalised legal text

A Version's identity is `Official identifier + legal-text Fingerprint`, where the Fingerprint is a hash of the normalised legal text the parser extracts, not of the Snapshot's raw bytes. The database never creates it. Review status and the Review log are keyed on it, and Answer records store it with the Snapshot Fingerprint the Version was built from. We chose this because the Library is rebuilt from the Archive ([0001](0001-archive-is-source-of-truth.md)), and reviews, rejections and audit references must survive a rebuild. Snapshots that differ only in formatting give the same Version, which matches the rule that a new Version needs a change in legal text.

## Considered Options

- **Database-generated IDs:** rejected. They don't survive a rebuild.
- **Keying on the first Snapshot that produced the Version:** rejected. It survives any parser change, but a review would then carry over silently to extracted text the Reviewer never saw.

## Consequences

If a parser change alters a Version's extracted text, the Version gets a new identity and starts as *not yet reviewed*. The Daily summary and the rebuild diff list these as "re-parsed, review reset", so a parser upgrade can't silently change reviewed law. A Rejected Version whose text is unchanged stays Rejected after a rebuild.

The identity covers only the legal text, so a parser fix that changes what is derived from it (Effective dates, structure, Amendment targets, Cross-references) would otherwise be dropped as a duplicate, or would inherit a review of different dates. Each Version therefore also has a **content Fingerprint** over that derived data. The same identity with a different content Fingerprint replaces the Version's contents and sets it back to *not yet reviewed*. We rejected keeping the Review status and only flagging the change, because a "reviewed" label would then sit on dates no Reviewer had seen. If an Instrument's text returns to wording it had before, the later Version carries an occurrence number so the two periods have different identities.

Normalisation (whitespace, quote styles, numbering format and similar) must be defined carefully once and changed rarely, because changing it resets reviews across the Library.

Rebuilds are loaded into a new **Generation** of the Library next to the active one. A Reviewer approves the switch after reading the rebuild diff, and the previous Generation is kept for rollback ([system design](../design/system-design.md) §6–§7, [0022](0022-events-over-kafka-with-version-bundles.md)).
