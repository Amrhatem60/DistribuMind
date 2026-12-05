# DistribuMind Backend

Spring Boot backend organized as a modular monolith with feature modules and Clean Architecture-inspired layers.

## Architecture

- `shared/`: cross-module concerns only (shared exceptions, common response/configuration components).
- `modules/<module>/domain/`: business model and domain types.
- `modules/<module>/application/`: use cases and application services.
- `modules/<module>/infrastructure/`: persistence adapters and Spring Data repositories.
- `modules/<module>/presentation/`: REST controllers and request/response DTOs.

The existing JPA entities remain in each module's `domain/model` package to preserve the current model and behavior. They are still persistence-aware; a future deeper clean-architecture refactor can separate pure domain objects from JPA persistence models if needed.

## Modules

`catalog`, `inventory`, `procurement`, `suppliers`, `warehouses`, `planning`, and `analytics`. Inventory transfers and procurement receiving remain feature slices within their owning modules.

## Requirements

- Java 25 (LTS)
- Maven 3.9+
- Docker Desktop (for local PostgreSQL)

## Run locally

1. Copy `.env.example` to `.env` and adjust credentials if needed.
2. Start PostgreSQL: `docker compose up -d`
3. Run the API: `mvn spring-boot:run`
4. Run tests: `mvn test`

Swagger UI: `http://localhost:8080/swagger-ui.html`

## Database migrations

Flyway migrations are under `src/main/resources/db/migration` (V1–V8). Before merging into the team's shared backend, coordinate migration version ownership to avoid duplicate version numbers.

## Notes

- Existing endpoint paths, service behavior, database migrations, and dependency declarations have been retained while packages were reorganized.
- Authentication/RBAC and notification integration remain dependent on the team's shared contracts, as described in the existing implementation scope.
- Verify the project in the team's Java/Maven environment with `mvn clean test`.
