# answering/schema-migrations Specification

## Purpose

Defines what Answering's migrated database schema provides. It starts with the `vector` extension that hybrid retrieval in PostgreSQL needs (ADR 0008).

## Requirements

### Requirement: Answering's database has the vector extension
After Answering's migrations have run, its database SHALL have the `vector` extension installed, at the pgvector version recorded in PRD §9. Answering's first migration SHALL create the extension when it is absent. Answering's role SHALL NOT be a superuser. Where only a superuser can create the extension, the database setup SHALL install it before Answering first migrates.

#### Scenario: Vector extension after migration
- **WHEN** Answering has started and migrated its database, in the local system or in an integration test
- **THEN** the `vector` extension is installed in Answering's database at the PRD §9 pgvector version

#### Scenario: Extension missing and not creatable
- **WHEN** Answering migrates a database that lacks the `vector` extension, as a role that cannot create it
- **THEN** the migration fails and Answering does not report healthy
