# 1DCutter-Back
Application to cutting optimization. Java+SpringBoot. Have JWT user authorization. It optimizes cutting given pieces on stock rods to minimize waste and reduce count of diffrent cut patterns.

Live version: <br>
https://cutter.grawires.pl/

![1dcutter](https://user-images.githubusercontent.com/17216772/209470560-a651757f-14c1-4861-8134-fb1e686b36d7.png)

# Local dev

Spring Boot 3.5 / Java 21 / PostgreSQL.

1. `docker compose -f .docker/docker-compose.yml up -d` — Postgres z danymi zgodnymi z `application.yml`
2. `mvn spring-boot:run` (API na :8080, Swagger UI: `/swagger-ui.html`)

Produkcja: k3s, workflow `.github/workflows/deploy-prod-k3s.yml` (sekrety w GitHub Environment `prod`: `DB_USERNAME`, `DB_PASSWORD`, opcjonalnie `JWT_SECRET`).
