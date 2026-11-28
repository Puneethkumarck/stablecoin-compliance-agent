# New versions go live immediately, labeled "not yet reviewed"

A new Version that passes the automatic Quality checks becomes citable straight away with the Review status *not yet reviewed*, instead of waiting for a Reviewer. We chose freshness over a human gate: a stale Library is a silent failure, while an unreviewed Citation is visible. Bad updates are contained by three things: Quality checks that hold back malformed Snapshots, the label on every Citation, and the Daily summary to Reviewers.

## Considered Options

- Review before publish: rejected. A slow Reviewer would let the Library fall days behind regulators.

## Consequences

Going live before review means a wrong Version can be cited for a while. A Reviewer can therefore **reject** a live Version. It then can't be cited, the Version before it applies again, and the rejection and its reason go into the Review log. Answer records that already cited it stay unchanged ([0009](0009-answer-records-are-immutable.md)). Instead, the Daily summary lists them so that someone can follow up with whoever asked.

The *not yet reviewed* label never expires with time. It stays until a Reviewer acts, and it is shown with the date the Version was added. The Daily summary counts Versions still unreviewed after a set age (say 14 days), so the review backlog can't grow unnoticed.
