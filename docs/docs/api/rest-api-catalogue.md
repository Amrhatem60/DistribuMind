# REST API Catalogue

> API conventions, endpoint catalogue, key endpoint behavior, security and consistency requirements.

**Source:** `project-documentation.pdf`, pages 25–26. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 25

09 · REST API Catalogue                                                                                                                                  DistribuMind · Project Documentation




 API conventions
 • Base path: /api/v1. Transport: HTTPS; payload format: JSON.
 • Authentication: Bearer access token (short-lived JWT + refresh) or secure session cookie — final choice TBD.
 • Use plural resource names; return consistent error objects and HTTP status codes.
 • List endpoints support page, pageSize, sort, search and relevant filters.
 • Use POST action endpoints for explicit state transitions such as confirm, receive, post, dispatch and complete.
 • Success: { "data": {...}, "meta": {...} } · Error: { "error": { "code": "VALIDATION_ERROR", "message": "...", "details": [...] } }

 Endpoint catalogue
  Module                   Endpoints (method + path)                                                                                                            Access
  Auth                     POST /auth/login; POST /auth/logout; GET /auth/me; POST /auth/refresh                                                                All authenticated users
  Users & roles            GET/POST /users; GET/PATCH /users/{id}; GET/POST /roles; PATCH /users/{id}/roles                                                     Admin
  Catalog                  GET/POST /products; GET/PATCH /products/{id}; GET/POST /categories; GET/POST /units                                                  Admin, Manager
  Suppliers                GET/POST /suppliers; GET/PATCH /suppliers/{id}; GET /suppliers/{id}/purchase-orders                                                  Purchasing
  Purchase orders          GET/POST /purchase-orders; GET/PATCH /purchase-orders/{id}; POST /purchase-orders/{id}/submit | approve | cancel                     Purchasing, Manager
  Goods receipts           GET/POST /goods-receipts; GET /goods-receipts/{id}; POST /goods-receipts/{id}/post                                                   Warehouse
  Warehouses               GET/POST /warehouses; GET/PATCH /warehouses/{id}; GET /warehouses/{id}/stock                                                         Admin, Warehouse
  Inventory                GET /inventory/balances; GET /inventory/movements; GET /inventory/alerts; POST /inventory/adjustments; POST /stock-transfers; POST   Warehouse, Manager
                           /stock-transfers/{id}/dispatch; POST /stock-transfers/{id}/receive
  Customers                GET/POST /customers; GET/PATCH /customers/{id}; GET /customers/{id}/account-summary; GET /customers/{id}/orders                      Sales, Finance
  Pricing                  GET/POST /price-lists; GET/PATCH /price-lists/{id}; POST /price-lists/{id}/items; GET /pricing/quote                                 Sales, Manager
  Sales orders             GET/POST /sales-orders; GET/PATCH /sales-orders/{id}; POST /sales-orders/{id}/confirm | cancel | fulfil                              Sales, Warehouse
  Credit                   GET /credit/exposure; GET /customers/{id}/credit-status; POST /customers/{id}/credit-overrides                                       Finance, Manager
  Invoices                 GET/POST /invoices; GET /invoices/{id}; POST /invoices/{id}/issue | void                                                             Finance
  Payments                 GET/POST /payments; GET /payments/{id}; POST /payments/{id}/allocations; GET /customers/{id}/payments                                Finance
  Fleet & delivery         GET/POST /vehicles; GET/PATCH /vehicles/{id}; GET/POST /delivery-plans; POST /delivery-plans/{id}/assign | dispatch; POST            Delivery Coordinator
                           /delivery-stops/{id}/complete
  Returns                  GET/POST /returns; GET /returns/{id}; POST /returns/{id}/inspect | approve | receive                                                 Warehouse, Finance
  Demand planning          GET /demand-plans; POST /demand-plans/generate; GET /demand-plans/{id}                                                               Manager, Purchasing
  Analytics                GET /analytics/dashboard | sales | inventory | delivery | receivables | profitability                                                Manager, Finance
  Scenarios                GET/POST /scenarios; GET /scenarios/{id}; POST /scenarios/{id}/run; GET /scenarios/{id}/comparison; POST /scenarios/{id}/explain ★   Manager
  Audit                    GET /audit-events; GET /audit-events/{id}                                                                                            Admin, Manager






---

## Source PDF page 26

09 · REST API Catalogue                                                                                                                                     DistribuMind · Project Documentation




 Key endpoint behavior
  Endpoint                                      Required behavior
  POST /goods-receipts/{id}/post                Validate receipt lines against PO; create stock movements; update PO received quantities; commit atomically.
  POST /stock-transfers/{id}/dispatch           Validate source stock; create outbound movement or in-transit state; prevent duplicate dispatch.
  POST /sales-orders/{id}/confirm               Resolve prices; validate customer status and credit policy; reserve stock if reservation is enabled.
  POST /sales-orders/{id}/fulfil                Validate fulfilment quantity; post stock issue; update fulfilment state atomically.
  POST /payments/{id}/allocations               Validate customer ownership and remaining invoice balance; update invoice balances atomically.
  POST /scenarios/{id}/run                      Read baseline snapshot; apply scenario inputs to calculation model; save outputs and assumptions; do not mutate operational records.
  POST /scenarios/{id}/explain ★                Send inputs + results (no personal data) to the AI service; store the returned explanation; on failure return results without explanation.


 API security and consistency
 • Every endpoint must check both role permission and relevant record scope.
 • Critical POST actions should be idempotent or reject repeated submissions safely.
 • Use optimistic version fields (@Version) or row locking for stock and payment concurrency.
 • Return validation errors with field-level details; never expose stack traces in production.
 • Document request/response schemas with springdoc-openapi (Swagger UI) as soon as implementation begins — this is the contract between frontend and backend.



