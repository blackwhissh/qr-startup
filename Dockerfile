FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY services ./services
ARG MODULE=content
RUN mvn -pl services/${MODULE} -am -DskipTests package

FROM eclipse-temurin:21-jre
ARG MODULE=content
RUN if [ "$MODULE" = "content" ]; then apt-get update && apt-get install -y --no-install-recommends nodejs && rm -rf /var/lib/apt/lists/*; fi
WORKDIR /app
COPY --from=build /src/services/${MODULE}/target/*.jar /app/app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
