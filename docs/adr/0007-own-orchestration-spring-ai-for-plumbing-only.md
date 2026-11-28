# Retrieval and verification logic is our own code; Spring AI provides only the model connection and vector search

Spring AI is used only to connect to the model and to run vector search. Everything else is explicit code we own and test: retrieving separately for each Jurisdiction, filtering by As-of date and Authority label, checking claims sentence by sentence, handling Gaps, and following Cross-references. We rejected framework-provided RAG and agent abstractions because the quality bar (100% Supported claims, 100% Gaps admitted) depends on exactly these steps behaving in a deterministic, auditable way.

## Note

Vector search itself is also our own SQL: it is exact, and the As-of date, Generation, Jurisdiction and Authority label filters run inside it ([system design](../design/system-design.md) §11). Spring AI provides the model connection and the embedding client, not the retrieval query.
