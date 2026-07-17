FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY ledger-core-service/pom.xml ledger-core-service/pom.xml
COPY ingestion-service/pom.xml ingestion-service/pom.xml
RUN chmod +x mvnw && ./mvnw -q -N install

# ingestion-service declares a test-scope dependency on ledger-core-service (used only by its
# in-process end-to-end test), so ledger-core-service has to be built and installed to the local
# repo before ingestion-service's own dependencies will resolve inside this isolated build.
COPY ledger-core-service/src ledger-core-service/src
RUN ./mvnw -q -pl ledger-core-service -Dmaven.test.skip=true install

COPY ingestion-service/src ingestion-service/src
RUN ./mvnw -q -pl ingestion-service -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /workspace/ingestion-service/target/ingestion-service-*.jar app.jar
EXPOSE 9090
ENTRYPOINT ["java", "-jar", "app.jar"]
