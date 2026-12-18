# Full source build (local Compose / ad-hoc). CD prefers Dockerfile.runtime + prebuilt jars.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY services/content/pom.xml services/content/pom.xml
COPY services/analytics/pom.xml services/analytics/pom.xml
COPY services/desk/pom.xml services/desk/pom.xml
ARG MODULE=content
# Resolve deps from POMs only so source edits reuse the Maven cache layer.
RUN mvn -pl services/${MODULE} -am -DskipTests dependency:resolve
COPY services ./services
RUN mvn -pl services/${MODULE} -am -DskipTests package

FROM eclipse-temurin:21-jre
ARG MODULE=content
RUN apt-get update \
  && apt-get install -y --no-install-recommends curl \
    $(if [ "$MODULE" = "content" ]; then echo nodejs; fi) \
  && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /src/services/${MODULE}/target/*.jar /app/app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
