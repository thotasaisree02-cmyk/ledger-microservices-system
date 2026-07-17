FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY ledger-core-service/pom.xml ledger-core-service/pom.xml
COPY ingestion-service/pom.xml ingestion-service/pom.xml
RUN chmod +x mvnw

COPY ledger-core-service/src ledger-core-service/src
RUN ./mvnw -q -pl ledger-core-service -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /workspace/ledger-core-service/target/ledger-core-service-*-exec.jar app.jar
EXPOSE 9091
ENTRYPOINT ["java", "-jar", "app.jar"]
