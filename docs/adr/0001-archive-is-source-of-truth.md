# The local archive of fetched bytes is the source of truth

Every Snapshot is stored as the exact bytes fetched from its Official source, with its Fingerprint and fetch metadata, in a permanent Archive. The database and search index are derived from the Archive and can be rebuilt from it at any time (for example after a parser improvement) without fetching anything again. We chose this over treating the parsed database as primary because sources change or disappear. It also lets us reprocess the whole Library cheaply, and it lets an auditor trace any Citation back to the original bytes.

## Consequences

Anything that must survive a rebuild cannot rely on IDs that only the database creates. Answer records must stay reproducible after a re-parse, so they keep the cited Passage text and its Fingerprint themselves, not just a pointer to a parsed row. See [0009](0009-answer-records-are-immutable.md).

The Archive is organised by Snapshot, never by Version, because Versions are worked out from it and must stay rebuildable. The layout is `sources/archive/<jurisdiction-path>/<instrument-type>/<official-identifier>/<fetch-timestamp>/`, holding `original.<ext>` and `meta.json`. The jurisdiction path follows the nesting (`us/ny`), and each folder is written once and never changed.
