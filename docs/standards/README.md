# Engineering Standards

> **For AI agents:** Start here. This file tells you which standards doc to load and when.

**Stack:** Java 25, Spring Boot 4.2, Gradle (Kotlin DSL), PostgreSQL + pgvector + full-text, Flyway, Spring AI (model connection and vector search only), MapStruct, Lombok
**Architecture:** Hexagonal (Ports & Adapters) + DDD + CQRS, two deployables (the ingester and Answering, [ADR 0019](../adr/0019-two-deployables-ingester-and-answering.md)) in one Gradle build, linked only by events on Kafka through a transactional outbox ([ADR 0022](../adr/0022-events-over-kafka-with-version-bundles.md)). The system design is in [`../design/system-design.md`](../design/system-design.md)

**Precedence:** Product decisions in [`../adr/`](../adr/) (4-digit, e.g. `0007`) override engineering decisions in [`engineering-decisions.md`](engineering-decisions.md) (3-digit, e.g. `ADR-002`). Domain terms come from [`../../CONTEXT.md`](../../CONTEXT.md).

---

## Tier 1: Foundation (read before writing any code)

| Doc | Answers |
|-----|---------|
| [tech-stack.md](tech-stack.md) | "What version of X do I use?" |
| [project-structure.md](project-structure.md) | "Where does this file go?" |
| [coding-standards.md](coding-standards.md) | "How do I write this code?" |
| [testing-standards.md](testing-standards.md) | "How do I test this code?" |

**Reading order:** tech-stack → project-structure → coding-standards → testing-standards

## Tier 2: Reference (look up when making a design decision)

| Doc | Answers |
|-----|---------|
| [engineering-decisions.md](engineering-decisions.md) | "Why this approach?" Each of the 23 engineering ADRs is marked Adopted, Adopted with changes, or Not adopted |
| [backend-patterns-template.md](backend-patterns-template.md) | "What's the standard pattern for X?" (Problem → Solution → Code) |

---

## Workflow for a new feature

```
1. DOMAIN MODEL
   Read: CONTEXT.md (use its terms), coding-standards.md §1-§2
   Read: engineering-decisions.md (ADR-002 records, ADR-003 hexagonal, ADR-011 UUID v7)
   Do:   Records, value objects, repository ports, model/embedding ports

2. APPLICATION LAYER
   Read: coding-standards.md §3, §7; backend-patterns-template.md (CQRS, REST API, error handling)
   Do:   Controllers, command/query handlers, API mappers

3. INFRASTRUCTURE LAYER
   Read: coding-standards.md §4; backend-patterns-template.md (persistence, migrations)
   Do:   JPA entities, repository adapters, RestClient source adapters, Flyway migrations

4. TESTING
   Read: testing-standards.md (incl. "Testing model-backed code")
   Do:   Unit, integration (Testcontainers pgvector), business, ArchUnit

5. CROSS-CUTTING
   Read: backend-patterns-template.md (security, multi-tenancy, observability, config)
```
