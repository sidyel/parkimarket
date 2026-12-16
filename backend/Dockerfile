# Préfixe du registre des images officielles ; vide = Docker Hub.
ARG BASE=
FROM ${BASE}eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
# Dépendances mises en cache tant que le pom ne change pas.
RUN ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests -Dspotless.check.skip=true

FROM ${BASE}eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --home-dir /app app && mkdir -p /app/data/uploads /app/secrets && chown -R app /app/data /app/secrets
COPY --from=build /app/target/backend-*.jar app.jar
USER app
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=5s --start-period=60s --retries=6 \
  CMD curl -fsS http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
