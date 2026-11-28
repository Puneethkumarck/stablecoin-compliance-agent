# syntax=docker/dockerfile:1
# One image definition for both deployables; Compose passes the module folder (design D7).
# Local runs and the Compose smoke check only: not a production image.

FROM eclipse-temurin:25-jdk AS build
# The module folder, for example ingester/ingester-app.
ARG MODULE
WORKDIR /workspace
COPY . .
# The cache mount keeps Gradle and the dependencies between local rebuilds. Compose builds both deployables at
# once, and two Gradle processes in separate containers time out on each other's cache locks, so the mount is
# locked: one build at a time uses it.
RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    ./gradlew --no-daemon --console=plain ":$(echo "${MODULE}" | tr / :):bootJar" \
    && cp "${MODULE}/build/libs/$(basename "${MODULE}").jar" /workspace/app.jar

FROM eclipse-temurin:25-jre
# The JRE image has neither curl nor wget, and the Compose health check needs one.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --create-home app
USER app
WORKDIR /app
COPY --from=build --chown=app /workspace/app.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
