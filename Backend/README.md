# DistribuMind Backend

Java 17 / Spring Boot modular monolith. Spring owns business logic and PostgreSQL access. Browser business routes use `/api/v1`; JWT authentication endpoints use `/auth`.

## Current module coverage

The API includes catalog and identity, sourcing and inventory, pricing, order-to-cash, delivery, returns, planning/scenarios and analytics. See the project progress records for tested workflow coverage and unresolved acceptance criteria.

## Run locally

Requirements: Java 17+, Maven 3.9+, Docker Desktop for local PostgreSQL and Testcontainers.

1. Copy `.env.example` to `.env` and configure local values. Never commit secrets.
2. Start PostgreSQL with `docker compose up -d`.
3. From this directory, start the API with `mvn spring-boot:run '-Dspring-boot.run.arguments=--spring.config.import=optional:file:.env[.properties]'`. Match `DB_URL` to the port in `POSTGRES_PORT`.
4. Run unit and integration tests with `mvn test`.

Swagger UI is available at `http://localhost:8080/swagger-ui.html` when the API runs.

## Database and migrations

Flyway migrations V1–V23 are under `src/main/resources/db/migration`. Hibernate uses `ddl-auto=validate`. V14 preserves existing receipts and derives purchase-order receiving status. V15 permits in-transit stock transfers. V16–V23 add price provenance, fulfilment/invoice allocation metadata, delivery events, return links, scenario snapshots, credit-note dates and reorder targets.

## AI integration

Spring calls FastAPI; the browser does not call the AI service. Configure the same random `AI_SERVICE_TOKEN` for Spring and FastAPI in non-development environments. The AI service accepts only typed allowlisted payloads and explains backend-supplied values; it does not calculate business outcomes.

## Implemented vehicle endpoints

- `GET /api/v1/vehicles` is available to MANAGER and DELIVERY roles.
- `POST /api/v1/vehicles` and `PATCH /api/v1/vehicles/{id}` are available to DELIVERY and persist audit events.
- This is a basic vehicle registry. Delivery assignment, planning and stop completion are not implemented. Duplicate registration numbers return HTTP 409.

## Verification limitations

`docker-compose.yml` starts PostgreSQL. Run Testcontainers tests with a separate disposable database. On Docker Desktop for Windows, use the named pipe and a client API version the engine accepts if its default negotiation fails:

```powershell
$env:DOCKER_HOST = 'npipe:////./pipe/docker_engine'
mvn '-Dapi.version=1.44' test
```

The root implementation progress report tracks verification evidence and remaining project scope.
