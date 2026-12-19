# Wzorem backend/Dockerfile w dev-whisper/CarWash, ale JDK 11 zamiast 21: Spring Boot 2.5.3 wnosi
# Lombok 1.18.20, który nie kompiluje na JDK 17+ (refactor/upgrade odłożony).
FROM maven:3.9-eclipse-temurin-11 AS build
WORKDIR /build
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 \
    mvn -q -B dependency:go-offline
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 \
    mvn -q -B package -DskipTests

FROM eclipse-temurin:11-jre-alpine
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
