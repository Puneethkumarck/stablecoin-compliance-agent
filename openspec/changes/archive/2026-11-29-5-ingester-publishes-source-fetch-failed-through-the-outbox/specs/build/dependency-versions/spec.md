# Spec Delta

## MODIFIED Requirements

### Requirement: PRD §9 records the confirmed versions and checks
The PRD §9 versions table SHALL record each confirmed version, with the date checked, and mark every one that differs from the earlier table. It SHALL record the outcome of each "verify before building" check this ticket owns.

#### Scenario: PostgreSQL major outcome recorded
- **WHEN** the PRD §9 table is read after this change
- **THEN** it states whether pgvector 0.8.7 supports PostgreSQL 19, how that was checked, and which major (19, or the fallback 18) the project uses

#### Scenario: Spring AI starter check recorded
- **WHEN** the PRD §9 table is read after this change
- **THEN** it states whether the Spring AI 2.1 Anthropic and pgvector starters resolve and start on Spring Boot 4.2, and that the check was a throwaway not kept as a dependency

#### Scenario: Changed versions are visible
- **WHEN** a confirmed version differs from the version the table listed before
- **THEN** the table shows the new version and notes the difference

#### Scenario: Items left to other tickets are marked
- **WHEN** the PRD §9 table is read after this change
- **THEN** the Bedrock check is marked as left to Stage 2

#### Scenario: namastack outcome recorded
- **WHEN** the PRD §9 table is read after this change
- **THEN** it names the pinned namastack outbox release and the date it was checked
- **AND** states how each of the three checks was confirmed: Spring Boot 4.2 support, retrying without a limit, and holding later records with the same key behind a failing one
