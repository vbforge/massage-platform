# Massage Platform

[![CI](https://github.com/vbforge/massage-platform/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/vbforge/massage-platform/actions/workflows/ci.yml)
[![Docker pulls](https://img.shields.io/docker/pulls/vladbogdadocker/massage-platform?logo=docker&label=Docker%20pulls)](https://hub.docker.com/r/vladbogdadocker/massage-platform)
[![Image size](https://img.shields.io/docker/image-size/vladbogdadocker/massage-platform/latest?logo=docker&label=Image%20size)](https://hub.docker.com/r/vladbogdadocker/massage-platform)

![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.2-6DB33F?logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring%20Security-JWT%20%2B%20refresh-6DB33F?logo=springsecurity&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8.4-4479A1?logo=mysql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-migrations-CC0200?logo=flyway&logoColor=white)
![Thymeleaf](https://img.shields.io/badge/Thymeleaf-server--rendered-005F0F?logo=thymeleaf&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![JUnit](https://img.shields.io/badge/JUnit-6-25A162?logo=junit5&logoColor=white)
![Testcontainers](https://img.shields.io/badge/Testcontainers-2-17A2B8)
![GitHub Actions](https://img.shields.io/badge/CI-GitHub%20Actions-2088FF?logo=githubactions&logoColor=white)

A small multi-tenant booking platform. Massage masters register their own salon, publish services and working
hours, and confirm or deny session requests. Clients find salons, subscribe, and request sessions.

## Features
- **Owners:** create and name a salon, manage services (price, duration, description), set weekly working hours,
  confirm or deny requests, cancel confirmed bookings.
- **Clients:** search salons by name, city or type of massage, subscribe, request a session from generated free
  slots, cancel (confirmed bookings up to 24 hours before), delete their own account.
- **Isolation:** every owner sees only their own salon data. Clients are global accounts linked to salons only
  through subscriptions. Owners cannot delete customers.
- **Not in v1:** email and SMS (the owner confirms by phone), several masters per salon, payments.

## Stack
Java 21, Spring Boot 4.0.2, Spring Security (JWT access token + rotating refresh token), Spring Data JPA,
Flyway, MySQL 8.4, Thymeleaf with a little JavaScript, JUnit 6 and Testcontainers 2.

## Run for development
```powershell
docker compose up -d          # MySQL 8.4 on localhost:3307
mvn spring-boot:run           # app on http://localhost:8080
```
Maven does not read `.env`, and the development configuration expects the database password `massage`.
If you have a `.env` file, keep `MYSQL_PASSWORD=massage` for this mode.

All the ways to start the app, and the CI and Docker Hub setup, are described in
[github-ci-dockerhub-integration.md](github-ci-dockerhub-integration.md).

## Run the whole stack in Docker
```powershell
Copy-Item .env.example .env
# put a random secret into JWT_SECRET (see below) and set the database passwords before the first start
docker compose --profile app up -d --build
docker compose ps
```
Open http://localhost:8080. Health check: http://localhost:8080/actuator/health.
Stop with `docker compose --profile app down` (add `-v` to also delete the database volume).

Generate a JWT secret in Windows PowerShell:
```powershell
$b = New-Object byte[] 48
$rng = New-Object System.Security.Cryptography.RNGCryptoServiceProvider
$rng.GetBytes($b)
[Convert]::ToBase64String($b)
```

## Run the published Docker image
CI publishes every successful build of `main` to
[Docker Hub](https://hub.docker.com/r/vladbogdadocker/massage-platform). No source code or build is needed,
only `docker-compose.remote.yml` and a `.env` file with `JWT_SECRET` next to it:
```powershell
docker compose -f docker-compose.remote.yml up -d
docker compose -f docker-compose.remote.yml ps        # wait for "healthy"
docker compose -f docker-compose.remote.yml logs app
docker compose -f docker-compose.remote.yml down      # add -v to also delete the data
```
This setup has its own database volume. It uses port 8080, so stop the local app first.

## CI/CD
GitHub Actions (`.github/workflows/ci.yml`):
- every push and pull request: `mvn verify` (unit and integration tests with Testcontainers);
- push to `main` with green tests: the image is built and pushed to Docker Hub as `latest` and `sha-<short-sha>`;
- tag `vX.Y.Z`: the image is also published as `X.Y.Z` and `X.Y`.

Required repository secrets: `DOCKERHUB_USERNAME` and `DOCKERHUB_TOKEN` (a Docker Hub access token with
read and write permission).

Release:
```powershell
git tag v1.0.0
git push origin v1.0.0
```

## Configuration
| Variable | Meaning | Default |
|---|---|---|
| `JWT_SECRET` | HMAC secret for access tokens, at least 32 bytes. Required with the `prod` profile | dev only value |
| `MYSQL_PASSWORD` / `MYSQL_ROOT_PASSWORD` | Database passwords. They only take effect when the volume is first created | `massage` / `rootpass` |
| `COOKIE_SECURE` | Send auth cookies only over HTTPS | `false` |
| `APP_TIMEZONE` | Timezone of the salons. Session times are stored in it | `Europe/Kyiv` |

Behind a reverse proxy set `COOKIE_SECURE=true`, terminate HTTPS at the proxy, and do not publish the
MySQL port.

## Tests
```powershell
mvn verify
```
Tests start a throwaway MySQL 8.4 with Testcontainers, so Docker must be running. The Compose database
is not needed.

### End-to-end flow with Postman
Import `postman/massage-platform.postman_collection.json`, start the app on port 8080 and run the whole
collection in its original order. It covers the auth API and the owner and client web flows. Each run creates
new test accounts and a salon.

## API (JSON)
```powershell
Invoke-RestMethod -Uri 'http://localhost:8080/api/auth/register' -Method Post -ContentType 'application/json' -Body '{"fullName":"Olena","email":"olena@test.com","password":"password123","role":"OWNER","salonName":"Amber Hands","city":"Kyiv"}'

Invoke-RestMethod -Uri 'http://localhost:8080/api/auth/login' -Method Post -ContentType 'application/json' -Body '{"email":"olena@test.com","password":"password123"}'

Invoke-RestMethod -Uri 'http://localhost:8080/api/me' -Method Get -Headers @{ Authorization = 'Bearer <accessToken>' }
```
Refresh with `POST /api/auth/refresh` and `{"refreshToken": "..."}`. Refresh tokens are single-use, and
replaying an old one revokes the whole chain.

## How it works
- **Security:** pages use HttpOnly cookies, the API uses the `Authorization` header. CSRF tokens in forms,
  a strict Content-Security-Policy, login throttling (5 failures per IP and email, 10 minutes).
- **Bookings:** free slots are generated from working hours and the service duration on a 30-minute grid.
  A booking takes a row lock on the salon before the overlap check, so two simultaneous requests for the same
  time cannot both succeed.
- **Schema:** managed only by Flyway (`src/main/resources/db/migration`), Hibernate just validates it.

## Ideas for the next versions
Email or SMS notifications, several masters per salon, owner account deletion, salon time zones,
pagination in the catalog, a shared login throttle (database or Redis), HTTPS and reverse proxy setup.