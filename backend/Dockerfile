# Backend images for the API and the import process (ADR-0008).
# Build one of them with --target api or --target import.

FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon :app-api:bootJar :app-import:bootJar

FROM eclipse-temurin:25-jre AS runtime
RUN groupadd --system myheatplan && useradd --system --gid myheatplan myheatplan
WORKDIR /app
USER myheatplan

FROM runtime AS api
# Liquibase sends product usage analytics to liquibase.com by default; opt out.
ENV LIQUIBASE_ANALYTICS_ENABLED=false
COPY --from=build /workspace/app-api/build/libs/app-api.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]

FROM runtime AS import
COPY --from=build /workspace/app-import/build/libs/app-import.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
