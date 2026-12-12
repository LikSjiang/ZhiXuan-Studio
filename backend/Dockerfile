# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-jammy AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system studio \
    && useradd --system --gid studio --home-dir /app --shell /usr/sbin/nologin studio \
    && mkdir -p /app \
    && chown -R studio:studio /app

WORKDIR /app
COPY --from=build --chown=studio:studio /workspace/studio-runtime/target/studio-0.0.1-SNAPSHOT.jar /app/studio.jar

USER studio
EXPOSE 8080
HEALTHCHECK --interval=20s --timeout=5s --start-period=40s --retries=5 \
  CMD curl -fsS http://127.0.0.1:8080/api/v2/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-XX:+UseG1GC", "-Djava.security.egd=file:/dev/urandom", "-jar", "/app/studio.jar"]
