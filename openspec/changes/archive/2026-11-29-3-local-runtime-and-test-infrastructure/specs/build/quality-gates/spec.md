# Spec Delta

## ADDED Requirements

### Requirement: Migration files trace to a ticket
Every database migration file in a deployable SHALL be named `V{N}__{TICKET}_{description}.sql`, where `{N}` is the version number, `{TICKET}` is the GitHub issue number of the ticket that adds it, and `{description}` is lower-case snake_case. The build SHALL fail on any migration file that does not match.

#### Scenario: Misnamed migration fails the build
- **WHEN** a migration file whose name does not match the pattern, for example one with a non-numeric ticket, is added to either deployable and `./gradlew build` runs
- **THEN** the build fails and names the file

#### Scenario: Correctly named migrations pass
- **WHEN** every migration file in both deployables matches the pattern
- **THEN** the check passes
