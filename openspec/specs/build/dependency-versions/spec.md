# build/dependency-versions Specification

## Purpose

Makes builds reproducible by pinning every dependency version in one place, and records the confirmed versions and the PRD §9 "verify before building" checks where the whole team reads them.

## Requirements

### Requirement: Versions are pinned in one catalog
Every external dependency and build plugin version of the Gradle build SHALL be pinned exactly, in the version catalog or by a BOM pinned there. The web app, which sits outside the Gradle build, pins its versions as its own requirement says. Build files SHALL NOT declare versions inline, except settings plugins, which cannot read the catalog: they are pinned exactly in the settings file and recorded in PRD §9. The build tool version SHALL also be pinned.

#### Scenario: No inline versions
- **WHEN** the build files are inspected
- **THEN** every dependency and plugin version comes from the version catalog or from a BOM pinned in it, apart from settings plugins pinned exactly in the settings file, and none is a dynamic or range version

#### Scenario: Same build tool everywhere
- **WHEN** the build runs on a developer machine or in CI
- **THEN** it runs on the same pinned build tool version

### Requirement: Pinned versions are confirmed releases
Every pinned version SHALL be a released, non-preview version confirmed to exist on Maven Central, the Gradle Plugin Portal or npm. Every pinned dependency or plugin that the build uses SHALL resolve from its public repository.

#### Scenario: Build resolves what it uses
- **WHEN** `./gradlew build` runs on a clean machine
- **THEN** every dependency and plugin the build uses resolves from its public repository

#### Scenario: No preview versions
- **WHEN** the version catalog is inspected
- **THEN** no entry is a milestone, release candidate, beta or snapshot version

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

#### Scenario: Frontend versions and the TypeScript choice recorded
- **WHEN** the PRD §9 table is read after the web app shell is added
- **THEN** it names the pinned React, TypeScript, Node and frontend build-tool versions with the date checked, and states which TypeScript major the project uses and why

### Requirement: The web app's versions are pinned exactly
Every npm dependency of the web app SHALL be pinned to an exact, released, non-preview version confirmed on npm, with a committed lockfile that installs reproducibly. The Node version SHALL be pinned exactly in one file, and CI and the web image SHALL use that version.

#### Scenario: No ranges
- **WHEN** the web app's package manifest is inspected
- **THEN** every dependency version is exact, with no range, tag or preview version

#### Scenario: Lockfile installs reproducibly
- **WHEN** the web app is installed from its lockfile on a clean machine
- **THEN** it installs exactly the locked versions, and fails if the manifest and lockfile disagree

#### Scenario: Node pin drifts
- **WHEN** the Node version used by the web image differs from the pinned Node version
- **THEN** the web app's lint step fails
