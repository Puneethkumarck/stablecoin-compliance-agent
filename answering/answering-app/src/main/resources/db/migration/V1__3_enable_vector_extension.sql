-- pgvector for meaning-based search in hybrid retrieval (ADR 0008).
-- pgvector is not a trusted extension, so only a superuser can create it. The local system's database setup
-- installs it before Answering first migrates, and this statement then does nothing. Where nobody installed it,
-- this fails, so Answering never starts without vector support (design D3).
CREATE EXTENSION IF NOT EXISTS vector;
