# Backend image (Spring Boot).
#   docker build -t fiskit-api server/
#
# Zero-downtime deploys:
# - Java runs as PID 1 (exec form): it receives the orchestrator's SIGTERM and Spring shuts down
#   gracefully (server.shutdown=graceful): it stops accepting requests and waits up to 30 s for the
#   in-flight ones. Set the orchestrator's grace period to at least 40 s.
# - The load balancer must use /actuator/health/readiness to decide whether to send traffic and
#   /actuator/health/liveness to decide whether to restart the container.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# Dependencies first: if only the code changes, this layer stays cached
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
# Tests run in CI before building the image
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
# Unprivileged user
RUN useradd --system --uid 10001 fiskit
WORKDIR /app
COPY --from=build /app/target/invoicing-api-*.jar app.jar
USER fiskit
EXPOSE 8080
# 75% of the container memory for the heap; the rest for threads, metaspace and buffers
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
