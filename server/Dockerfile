# Imagen del backend (Spring Boot). / Backend image.
#   docker build -t fiskit-api server/
#
# Despliegue sin cortes / zero-downtime deploys:
# - Java corre como PID 1 (forma exec): recibe el SIGTERM del orquestador y Spring hace el apagado
#   ordenado (server.shutdown=graceful): deja de aceptar pedidos y espera hasta 30 s los que están
#   en curso. Configurá el período de gracia del orquestador en al menos 40 s.
# - El balanceador debe usar /actuator/health/readiness para decidir si manda tráfico y
#   /actuator/health/liveness para decidir si reinicia el contenedor.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# Primero las dependencias: si solo cambia el código, esta capa queda en caché
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
# Los tests corren en CI antes de construir la imagen / Tests run in CI before building the image
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
# Usuario sin privilegios / unprivileged user
RUN useradd --system --uid 10001 fiskit
WORKDIR /app
COPY --from=build /app/target/facturacion-api-*.jar app.jar
USER fiskit
EXPOSE 8080
# 75 % de la memoria del contenedor para el heap; el resto para hilos, metaspace y buffers
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
