# Every answer is stored permanently as a self-contained, immutable answer record

Every Answer produces an Answer record that is never edited, and is deleted only as described below. It holds the Question, an Asker reference, time, Assumptions, As-of date, the full Answer, the model used, and for each Citation a **verbatim copy of the cited Passage text** with its Provision path, Version, Snapshot Fingerprint and Review status. Compliance teams must be able to show an auditor exactly what the tool said and on which text, even after the law has changed. How long records are kept is undecided (PRD open question 1), so everything is kept until then. The record is also the basis for pinning answers to decisions and exporting them as PDF later.

## Considered Options

- **Pointer to the Version only:** rejected. The Library is rebuilt from the Archive ([0001](0001-archive-is-source-of-truth.md)), and a re-parse can change Passage boundaries, IDs and text. A record that only points would then show text the user never saw.
- **Keep every past parse forever:** rejected. It is heavier, and it would still tie the audit trail to old parser output.

## Consequences

Answer records duplicate Library text, which is deliberate. The Provision path and Snapshot Fingerprint still let an auditor trace a quote back to the original bytes in the Archive.

The content of a record never changes, but **personal data is kept out of it**. The record stores a tenant-scoped Asker reference instead of a name or email, and the link from reference to person lives separately. Erasure of a person (for example under GDPR Art. 17) cuts that link and leaves the record intact for audit. A Tenant's records can be deleted only as a whole, only at the Tenant's request, and only once its retention period allows. That deletion is itself logged. Personal data inside the Question text is not scrubbed automatically; that is the Tenant's responsibility and should be stated in the terms. We rejected "truly permanent, no exceptions" because it would fail the first erasure request from a SaaS customer.
