# Wzorem backend/Dockerfile w dev-whisper/CarWash (Spring Boot 3.5, Java 21).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 \
    mvn -q -B dependency:go-offline
COPY src ./src
# Testy (H2 w pamięci, bez zewnętrznej bazy) są częścią builda — czerwone testy = brak obrazu = brak deployu.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -q -B package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
