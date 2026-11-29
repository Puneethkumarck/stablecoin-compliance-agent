# runtime/database-isolation Specification

## Purpose

Keeps each deployable's data in its own database, reachable only by that deployable's role, so neither deployable can read or write the other's tables (system design §2).

## Requirements

### Requirement: One database and one role per deployable
The local PostgreSQL instance SHALL hold one database for the ingester and one for Answering. Each database SHALL be owned by its own login role, and each deployable SHALL connect only as its own role.

#### Scenario: Each role reaches its own database
- **WHEN** the ingester's role connects to the ingester's database, and Answering's role connects to Answering's database
- **THEN** both connections succeed

### Requirement: No role can connect to the other deployable's database
The ingester's role SHALL NOT be able to connect to Answering's database, Answering's role SHALL NOT be able to connect to the ingester's database, and `PUBLIC` SHALL hold no connect privilege on either database.

#### Scenario: Ingester role refused by Answering's database
- **WHEN** the ingester's role, with its correct password, tries to connect to Answering's database
- **THEN** the connection is refused for lack of permission

#### Scenario: Answering role refused by the ingester's database
- **WHEN** Answering's role, with its correct password, tries to connect to the ingester's database
- **THEN** the connection is refused for lack of permission

#### Scenario: PUBLIC holds no connect privilege
- **WHEN** the privileges on both deployable databases are inspected
- **THEN** `PUBLIC` has no connect privilege on either

### Requirement: Isolation is set up from empty volumes
The databases, roles and privileges SHALL be created automatically the first time PostgreSQL starts on an empty volume, with no manual step.

#### Scenario: First start on an empty volume
- **WHEN** PostgreSQL starts for the first time on an empty volume
- **THEN** both databases and both roles exist with the privileges above before either deployable connects
