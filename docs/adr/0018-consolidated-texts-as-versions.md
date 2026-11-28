# Consolidated texts serve as versions, backed by the amending instruments

Where an Instrument has been amended, each official Consolidated text (EUR-Lex/Cellar consolidations for the EU, the eCFR for the US) becomes a Version of that Instrument. Each Version records which Amending instruments produced it, and those are ingested as Instruments in their own right. A Citation to a Consolidated text carries a fixed note that it is not authentic and names the Authentic text it rests on (*"authentic source: Regulation (EU) 2026/xxx Art. N"*). This bends the "official texts only" rule ([0003](0003-primary-sources-only-with-authority-labels.md)): consolidations are official publications, but they have no legal force. We accept that because it is how practitioners read amended law.

## Considered Options

- **Apply the amending acts to the original text ourselves:** rejected. Every step would use authentic text, but parsing instructions like "paragraph 1 is replaced by…" is complex and easy to get wrong.
- **Authentic texts only:** rejected. Answers would have to stitch the current wording together from several acts.

## Consequences

Official consolidations can lag behind amendments. When an Amending instrument is ingested, the system records which Provisions it changes (its Amendment targets). Recording the targets is much easier than applying the changes, so we do only that. For an As-of date when an Amendment target is in Pending consolidation (its change has taken effect, but no Consolidated text includes it yet), the Citation points at the Amending instrument's provision and carries the note *"amended by Regulation (EU) 2026/xxx Art. N from D; consolidated text not yet published"*. Provisions that were not changed are still cited from the latest Consolidated text. We rejected citing the outdated consolidation with a warning (the Law section would contain sentences that are no longer true) and reporting a Gap (it would fail users exactly when the law has just changed).
