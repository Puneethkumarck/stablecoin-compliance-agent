# Hybrid retrieval in PostgreSQL (pgvector plus full-text) with no separate search engine

Meaning-based search (pgvector) and keyword search (PostgreSQL full-text) both run in the same PostgreSQL database that holds Versions and Answer records. Legal questions often turn on exact terms and provision numbers ("Art. 36", "§ 4(a)"), which keyword search finds and embeddings miss. Keeping both in one store lets date and label filters, tenant scoping and retrieval share one transactional view. We accept weaker vector-search scaling than a dedicated vector database in exchange for one store to run and back up.

## Note

[0019](0019-two-deployables-ingester-and-answering.md) splits the backend into two deployables, but the Library, review state and Answer records all live in Answering's database, so this decision stands as written. Vector search starts as exact search and moves to an approximate index only when measured search time calls for it ([system design](../design/system-design.md) §11).
