# DistribuMind Backend

Java 17 / Spring Boot modular monolith. Spring owns business logic and PostgreSQL access. Browser business routes use `/api/v1`; JWT authentication endpoints use `/auth`.

## Current module coverage

The API includes catalog and identity, sourcing and inventory, pricing, order-to-cash, delivery, returns, planning/scenarios and analytics. See the project progress records for tested workflow coverage and unresolved acceptance criteria.

## Run locally

Requirements: Java 17+, Maven 3.9+, Docker Desktop for local PostgreSQL and Testcontainers.

1. Copy `.env.example` to `.env` and configure local values. Never commit secrets.
2. Start PostgreSQL with `docker compose up -d`.
3. From this directory, run `mvn spring-boot:run "-Dspring-boot.run.arguments=--spring.config.import=optional:file:.env[.properties]"` in Windows CMD. Match `DB_URL` to the port in `POSTGRES_PORT`.
4. Run unit and integration tests with `mvn test`.

Swagger UI is available at `http://localhost:8080/swagger-ui.html` when the API runs.

## Database and migrations

Flyway migrations V1–V28 are under `src/main/resources/db/migration`. Hibernate uses `ddl-auto=validate`. V24 adds assistant conversations and messages. V25 adds idempotent requests and quota events. V26 adds an unassigned delivery coordinator role. V27 adds registration rate windows. V28 records explanation provenance.

The populated V23 upgrade rehearsal compares pre-existing rows through V24 and the current migrations using Testcontainers. Project data is outside the rehearsal. See the [isolated browser suite and CMD startup](../verification/phase21/README.md).

## AI integration

Spring calls FastAPI with typed, bounded context and the shared `AI_SERVICE_TOKEN`. ADMIN and MANAGER can use `/api/v1/assistant/conversations` and `/api/v1/analytics/workspace`. See the [local startup and Claude setup](../DISTRIBUMIND_AI_INTEGRATION_GUIDE.md).

## Implemented vehicle endpoints

- `GET /api/v1/vehicles` is available to Manager and Delivery Coordinator.
- `POST /api/v1/vehicles` and `PATCH /api/v1/vehicles/{id}` require Delivery Coordinator and persist audit events.
- Delivery plans reference the vehicle registry and track planned stops through completion. Duplicate registration numbers return HTTP 409.

## Verification limitations

`docker-compose.yml` starts PostgreSQL. Run Testcontainers tests with a separate disposable database. On Docker Desktop for Windows, use the named pipe and a client API version the engine accepts if its default negotiation fails:

```powershell
$env:DOCKER_HOST = 'npipe:////./pipe/docker_engine'
mvn '-Dapi.version=1.44' test
```

The root implementation progress report tracks verification evidence and remaining project scope.
