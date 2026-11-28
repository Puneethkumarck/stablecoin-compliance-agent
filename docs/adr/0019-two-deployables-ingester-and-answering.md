# Two deployables, the ingester and Answering, each with its own database

The backend is two deployables. The **ingester** fetches from Official sources into the Archive, runs the ingestion pipeline and rebuilds, and publishes an event for each parsed Version. It serves no API. **Answering** holds and serves the Library, owns review state, and is the only service with an API: login, every Role, Questions, Answers, Answer records and Profiles. Each has its own PostgreSQL database, and neither reads or writes the other's. They never call each other; the ingester's events are the only link ([0022](0022-events-over-kafka-with-version-bundles.md)). We split them because their loads are opposite: a full rebuild re-parses and re-embeds the whole Archive, while answering is user-facing and makes many model calls per Answer.

## Considered Options

- **One deployable with an ingest role and a serve role switched by configuration:** rejected by the owner in favour of a real split.
- **A shared database:** rejected. It couples the two at the schema level.
- **The Library deployable keeps the Library and serves a query API to Answering:** this was the first design. It was replaced because every retrieval round crossed the network, the final citability check and the Answer record insert sat in different databases, and Answering could not work while the Library service was down.

## Consequences

The Library lives in Answering's database, so search, the As-of date and Authority label filters, review state and Answer records share one transactional view, as [0008](0008-hybrid-retrieval-in-postgres.md) originally assumed. Review status, the Review log and the citability timeline are owned by Answering. A rejection is a local write and takes effect at once, so event lag can only delay new text arriving and can never let a Rejected Version be cited. The last check that every cited Version is still citable runs in the same transaction as the Answer record insert.

The ingester's database holds only the record of Snapshots, the pipeline's processing state and the outbox tables. The Daily summary is put together in Answering from its own database.

One repository and one Gradle build hold four modules: `ingester`, `ingester-api` (event records, Version bundle and manifest formats), `answering` and `answering-api`. There is no shared domain module. See [system design](../design/system-design.md) §1–§5.
