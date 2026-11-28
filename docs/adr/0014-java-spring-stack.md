# Java 25 and Spring Boot for the backend, despite Python being the usual AI stack

The backend is Java 25 (LTS) on Spring Boot 4.2 with Spring AI. The frontend is React (TypeScript). The owner confirmed the reasons on 2026-11-28:

- **Team expertise.** The people building and maintaining it work mainly in Java and Spring, so it is faster to build and easier to keep healthy.
- **Ops and enterprise fit.** The JVM is straightforward to run, and financial-services buyers and their security reviews are comfortable with it, which matters for the later SaaS stage.

Java's XML tooling (useful for Formex, USLM and Federal Register XML) and its static typing are helpful side effects, but they were not the reasons for the choice. They must not be cited as reasons for later decisions.

## Consequences

The cost is a thinner AI ecosystem than Python's. [0007](0007-own-orchestration-spring-ai-for-plumbing-only.md) reduces that cost, because the AI-specific logic is our own code anyway.
