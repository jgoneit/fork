# syntax=docker/dockerfile:1.7

ARG TEMURIN_VERSION=25.0.3_9

FROM eclipse-temurin:${TEMURIN_VERSION}-jdk-alpine AS builder
WORKDIR /workspace

COPY --chmod=0755 gradlew ./gradlew
COPY gradle ./gradle
COPY settings.gradle.kts build.gradle.kts ./

RUN --mount=type=cache,id=fork-gradle,target=/root/.gradle \
    ./gradlew --no-daemon --version

COPY src ./src

RUN --mount=type=cache,id=fork-gradle,target=/root/.gradle \
    set -eu; \
    ./gradlew --no-daemon bootJar; \
    jar="$(find build/libs -maxdepth 1 -name '*.jar' ! -name '*-plain.jar' -print -quit)"; \
    test -n "$jar"; \
    cp "$jar" /workspace/app.jar

FROM eclipse-temurin:${TEMURIN_VERSION}-jre-alpine AS runtime

RUN apk add --no-cache curl \
    && addgroup -S -g 10001 spring \
    && adduser -S -D -H -u 10001 -G spring spring

WORKDIR /app

COPY --from=builder --chown=10001:10001 /workspace/app.jar ./app.jar

ENV HOME=/tmp
USER 10001:10001

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=5 \
    CMD curl --fail --silent http://localhost:8080/actuator/health > /dev/null || exit 1

ENTRYPOINT ["java", "-Duser.timezone=UTC", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
