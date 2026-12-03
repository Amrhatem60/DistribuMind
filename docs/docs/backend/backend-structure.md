# Backend Layered Structure

> Spring Boot package/layer structure and backend development guidance.

**Source:** `project-documentation.pdf`, pages 22–23. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 22

07 · Backend Layered Structure (Spring Boot)                                                                                                         DistribuMind · Project Documentation




 The backend is organized by business module, with each module following the same layers. Controllers handle HTTP; application services coordinate use cases; domain
 code contains business rules; repositories handle persistence; DTOs validate input and shape responses.




                                                                                                        Layer responsibilities
                                                                                                        Layer              Responsibilities                          Example
                                                                                                        Controllers        Define endpoints, parse                   POST /api/v1/sales-orders
                                                                                                                           path/query/body, call use case, map
                                                                                                                           result to HTTP.
                                                                                                        DTO / Validation   Validate types, required fields,          CreateSalesOrderRequest
                                                                                                                           ranges and allowed values.
                                                                                                        Application        Coordinate workflows and                  ConfirmSalesOrderService
                                                                                                        services           transaction boundaries.
                                                                                                        Domain             Business rules, entities, calculations,   CreditPolicy;
                                                                                                                           status transitions.                       StockAvailability
                                                                                                        Repositories       Read/write persistence through            SalesOrderRepository
                                                                                                                           Spring Data JPA interfaces.
                                                                                                        Infrastructure     Hibernate, Flyway, logging and            AiServiceClient
                                                                                                                           external adapters.






---

## Source PDF page 23

07 · Backend Layered Structure (Spring Boot)                                                                                                  DistribuMind · Project Documentation




 Important implementation rules
 • Controllers must not contain business calculations or direct SQL.
 • Services must own transaction boundaries (@Transactional) for stock, invoice and payment posting.
 • Use BigDecimal for money; never use binary floating point for currency calculations.
 • Use enums or validated state transitions for document statuses.
 • Keep read models / report queries separate from write workflows where reporting becomes complex.
 • Create unit tests (JUnit 5 + Mockito) for credit checks, price resolution, stock availability, invoice balance and profit calculations.

 Recommended folder structure
   backend/ (Spring Boot, Maven/Gradle)
    src/main/java/com/distribumind/
     DistribuMindApplication.java
     config/         security, jackson, openapi, cors
     common/         errors, pagination, audit, util
     modules/
      auth/ users/ catalog/ suppliers/ procurement/
      warehouses/ inventory/ customers/ pricing/
      sales/ finance/ delivery/ returns/ planning/
      analytics/ audit/
        (each module: controller, service, domain,
          repository, dto)
     integration/                                                                                       ai-service/ (Python / FastAPI)
      ai/            AiServiceClient (WebClient)                                                         app/
      maps/ email/ (optional adapters)                                                                    main.py
    src/main/resources/                                                                                   routers/   scenario.py kpi.py demand.py
     application.yml                                                                                      services/ claude_client.py prompts.py
     db/migration/ V1__init.sql ...                                                                       schemas/   request / response models
    src/test/java/ unit/ integration/                                                                     config.py (env vars)
    pom.xml                                                                                              requirements.txt Dockerfile



