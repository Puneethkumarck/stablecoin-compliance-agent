# syntax=docker/dockerfile:1
# One image definition for both deployables; Compose picks the final stage with build.target (design D7, #51 D7).
# Local runs and the Compose smoke check only: not a production image.

# Where the deployable jars come from (#51 design D11): "build" compiles them in the image build, so a local
# `docker compose up --build` needs no JDK; "prebuilt" copies the jars already built on the host, as CI does.
# Compose passes it from DEPLOYABLE_JARS. BuildKit builds only the stage the choice names.
ARG JARS=build

# One Gradle run builds both deployables' jars. The stage takes no argument, so both Compose services ask BuildKit
# for the same stage, and it runs once. The cache mount keeps Gradle and the dependencies between local rebuilds,
# and is locked: two Gradle processes in separate containers time out on each other's cache locks.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    ./gradlew --no-daemon --console=plain :ingester:ingester-app:bootJar :answering:answering-app:bootJar \
    && mkdir /jars \
    && cp ingester/ingester-app/build/libs/ingester-app.jar /jars/ingester.jar \
    && cp answering/answering-app/build/libs/answering-app.jar /jars/answering.jar

# The jars ./gradlew bootJar wrote on the host; .dockerignore lets exactly these two through.
FROM scratch AS prebuilt
COPY ingester/ingester-app/build/libs/ingester-app.jar /jars/ingester.jar
COPY answering/answering-app/build/libs/answering-app.jar /jars/answering.jar

FROM ${JARS} AS jars

FROM eclipse-temurin:25-jre AS runtime
# The JRE image has neither curl nor wget, and the Compose health check needs one.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --create-home app
USER app
WORKDIR /app
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

FROM runtime AS ingester
COPY --from=jars --chown=app /jars/ingester.jar app.jar

FROM runtime AS answering
COPY --from=jars --chown=app /jars/answering.jar app.jar
