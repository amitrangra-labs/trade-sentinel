# Multi-stage build. The build stage needs only a JDK — the Maven Wrapper (./mvnw) fetches Maven
# itself — so there is no guesswork about a combined maven+JDK26 base image.

FROM amazoncorretto:26 AS build
WORKDIR /app
COPY . .
RUN chmod +x mvnw && ./mvnw -B -ntp -DskipTests clean package

FROM amazoncorretto:26
WORKDIR /app
COPY --from=build /app/target/trade-sentinel-*.jar /app/app.jar
# Mode, broker, data source and the Postgres store come from the `render` Spring profile
# (application-render.properties), activated by SPRING_PROFILES_ACTIVE=render in render.yaml.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
