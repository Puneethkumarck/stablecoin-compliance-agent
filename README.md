# Stablecoin Regulation Compliance Agent

Answers stablecoin-regulation questions from official legal texts, citing every legal statement to the exact provision in effect on the as-of date. The product spec is [docs/PRD.md](docs/PRD.md).

## Prerequisites

- Docker with Compose v2 (`docker compose version`). Docker must be running for `./gradlew build` too, because the integration tests start PostgreSQL and Kafka with Testcontainers.
- JDK 25, only for running Gradle on the host. If it isn't installed, Gradle downloads it.
- Node 26.13.1 or a later 26.x release (`web/.nvmrc`), only for working on the web app outside Docker. npm refuses to install under another Node.

## Run the local system

```bash
docker compose up
```

This builds both deployables and the web app, and starts PostgreSQL with pgvector, Kafka, the embedding server, the ingester, Answering and the web app. Every service has a health check. The first start downloads the images and the embedding model, which takes a few minutes. Add `-d --wait` to run it in the background and return once every service is healthy.

| Service | Address from the host |
|---|---|
| Web app | http://localhost:3000 |
| Answering (API and health) | http://localhost:8080/actuator/health |
| PostgreSQL | `localhost:5432`, databases `ingester` and `answering`, each with the role of the same name and the default password of the same name |
| Kafka | `localhost:9094` |
| Embedding server | http://localhost:8090/health |

The ingester publishes no port. Its health is on port 8081 inside the Compose network only.

The web app calls Answering only through `/answering/` on its own address, which its nginx forwards to `ANSWERING_BASE_URL` (`http://answering:8080` in Compose). It shares a network with Answering alone, so it cannot reach the ingester.

After changing code, rebuild the deployables:

```bash
docker compose up --build
```

To stop and delete all data, including the databases and the downloaded model:

```bash
docker compose down -v
```

## Build and test

```bash
./gradlew build
```

This runs formatting, unit, integration and business tests, and coverage. It builds no container image.

## Web app

The React/TypeScript app is in `web/`, outside the Gradle build. From `web/`:

```bash
npm ci              # install the locked versions
npm run dev         # dev server on http://localhost:5173
npm run lint        # ESLint, no warnings allowed, plus the Node pin check
npm run typecheck   # TypeScript
npm test            # component tests (Vitest)
npm run build       # production build into dist/
```

The dev server forwards `/answering/` to `ANSWERING_BASE_URL`, `http://localhost:8080` by default, so run Answering first (for example `docker compose up -d --wait answering`). CI runs `npm ci`, `lint`, `typecheck`, `test` and `build` in the `build` check.

## Evaluation suite

```bash
./gradlew evaluationTest
```

It scores Answers against the approved Test set with the real model. It needs no API key until the Test set has its first Approved answers.

## Compose smoke check

```bash
scripts/compose-smoke.sh
```

CI runs this on every pull request, except one that changes only documentation and web app source (`web/src/`, `web/scripts/` and the web lint and TypeScript config); `scripts/ci-changes.sh` holds the rules. CI builds the deployable jars on the runner first and runs it with `DEPLOYABLE_JARS=prebuilt`, so the images copy those jars instead of compiling them; locally the image build compiles them itself. It starts the local system from empty volumes, checks health, database isolation and configuration, restarts it, and removes it with its volumes at the end.
