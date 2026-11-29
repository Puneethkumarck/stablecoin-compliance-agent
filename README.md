# Stablecoin Regulation Compliance Agent

Answers stablecoin-regulation questions from official legal texts, citing every legal statement to the exact provision in effect on the as-of date. The product spec is [docs/PRD.md](docs/PRD.md).

## Prerequisites

- Docker with Compose v2 (`docker compose version`). Docker must be running for `./gradlew build` too, because the integration tests start PostgreSQL and Kafka with Testcontainers.
- JDK 25, only for running Gradle on the host. If it isn't installed, Gradle downloads it.

## Run the local system

```bash
docker compose up
```

This builds both deployables and starts PostgreSQL with pgvector, Kafka, the embedding server, the ingester and Answering. Every service has a health check. The first start downloads the images and the embedding model, which takes a few minutes. Add `-d --wait` to run it in the background and return once every service is healthy.

| Service | Address from the host |
|---|---|
| Answering (API and health) | http://localhost:8080/actuator/health |
| PostgreSQL | `localhost:5432`, databases `ingester` and `answering`, each with the role of the same name and the default password of the same name |
| Kafka | `localhost:9094` |
| Embedding server | http://localhost:8090/health |

The ingester publishes no port. Its health is on port 8081 inside the Compose network only.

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

## Evaluation suite

```bash
./gradlew evaluationTest
```

It scores Answers against the approved Test set with the real model. It needs no API key until the Test set has its first Approved answers.

## Compose smoke check

```bash
scripts/compose-smoke.sh
```

CI runs this on every push and pull request that changes more than documentation. It starts the local system from empty volumes, checks health, database isolation and configuration, restarts it, and removes it with its volumes at the end.
