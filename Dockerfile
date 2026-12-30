# Multi-stage build for BoliBazz (Spring Boot 4.2 + React 19 single JAR)
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY app/pom.xml app/pom.xml
COPY web/package.json web/package-lock.json web/

# Pre-fetch Maven dependencies (layer-cached when pom.xml is unchanged)
RUN chmod +x mvnw && ./mvnw -B -pl app dependency:go-offline

COPY app/src app/src
COPY web web

# Build React bundle into the Spring Boot JAR (skip tests here; CI/local runs mvnw verify)
RUN ./mvnw -B -pl app -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl fontconfig \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --create-home --home-dir /app --shell /usr/sbin/nologin bolibazz \
    && mkdir -p /app/exports /app/backups \
    && chown -R bolibazz:bolibazz /app

COPY --from=build /workspace/app/target/bolibazz-app-*.jar /app/bolibazz.jar
RUN chown bolibazz:bolibazz /app/bolibazz.jar

USER bolibazz
EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0" \
    BOLIBAZZ_EXPORT_DIR="/app/exports" \
    BOLIBAZZ_BACKUP_DIR="/app/backups"

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD curl -fsS http://localhost:8080/actuator/health >/dev/null || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/bolibazz.jar"]
