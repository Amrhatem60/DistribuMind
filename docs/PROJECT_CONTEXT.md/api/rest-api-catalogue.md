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




---

## Current source implementation notes (2026-12)

The catalogue above is the approved target contract, not a claim that every listed endpoint exists. Current additional endpoints are:

- `GET /api/v1/analytics/dashboard?from=&to=&warehouseId=` — supported operational counts; financial/delivery metrics are explicitly unavailable.
- `GET /api/v1/analytics/dashboard/summary?from=&to=&warehouseId=` — AI explanation of only the returned operational counts and limitations.
- `GET /api/v1/inventory/demand-plan?from=&to=&coverageDays=&warehouseId=` — deterministic plan based on ISSUE_OUT stock movement proxy.
- `GET /api/v1/inventory/demand-plan/insights?from=&to=&coverageDays=&warehouseId=` — AI explanation of computed demand plan rows; the proxy is passed as an explicit source limitation.
- `GET /api/v1/roles` — fixed role listing (ADMIN only); dynamic role/permission CRUD is not implemented.
- Authenticated notification list/read endpoints under `/api/v1/notifications` are owner-scoped.

Vehicle registry implements `GET /api/v1/vehicles` (Manager and Delivery Coordinator), `POST /api/v1/vehicles` and `PATCH /api/v1/vehicles/{id}` (Delivery Coordinator). Create/update writes audit events and duplicate registration numbers return HTTP 409.

Purchase-order drafts use `PUT /api/v1/purchase-orders/{id}` for editing. Receipt lines carry `receivedQuantity` and optional `acceptedQuantity`, which defaults to the received quantity. Posting updates order status to `PARTIALLY_RECEIVED` or `RECEIVED` based on physical receipts and posts only accepted stock. A manager can close the remaining quantity of a partly received order via the existing cancel action. The order is recorded as `CLOSED`.

Stock transfers use `POST /api/v1/inventory/transfers/{id}/dispatch` and `POST /api/v1/inventory/transfers/{id}/receive` for WAREHOUSE. Dispatch deducts source stock and sets `IN_TRANSIT`. Receive adds the dispatched stock to the destination and sets `POSTED`. The existing `/post` operation still supports atomic transfers for existing callers.

Managers can create, list, read, calculate and explain What-If scenarios. The baseline period is an inclusive `YYYY-MM-DD/YYYY-MM-DD` string. Calculations persist the formula version, source snapshot, metrics, assumptions and limitations. Explanation requires saved metrics and accepts a response language.

Pricing uses `GET/POST /api/v1/price-lists`, `GET/PATCH /api/v1/price-lists/{id}`, and `POST /api/v1/price-lists/{id}/items`. Managers maintain lists and tiers. `GET /api/v1/pricing/quote?customerId=&productId=&quantity=&date=` returns the source list, currency, minimum quantity and unit price. Customer-specific rules take precedence over general rules. The highest qualifying tier wins within a list. Overlapping same-priority prices for the same product are rejected. Sales Representatives can access customer-specific pricing for assigned customers.

Credit status uses `GET /api/v1/customers/{id}/credit-status` for Managers, Finance and scoped Sales Representatives. It reports unpaid issued invoices net of allocations and approved credit notes plus uninvoiced confirmed commitments. `PATCH /api/v1/customers/{id}/credit-limit` accepts `{"creditLimit": 250.00}` and records an audit event for Manager or Finance changes.

Sales orders expose list, draft create/edit, confirm and cancel. Confirmation can use a Manager's `creditReason` and `discountReason` for approved exceptions. `POST /sales-orders/{id}/fulfil` requires a UUID `Idempotency-Key` and order-item quantities.

Invoices are drafted from posted fulfilments and then issued or voided. `POST /payments` requires a UUID `Idempotency-Key` and explicitly allocates the full payment across the customer's invoices in one transaction. Partial payment of an invoice is supported.

Delivery plans provide driver options, route creation, assignment, dispatch, stop updates, cancellation and completion under `/delivery-plans`. Returns provide eligible invoice lines, request, inspection, approval and receiving under `/returns`. Profitability reporting is available at `/analytics/profitability`.

## Phase 2.1 contracts

- `GET /api/v1/delivery-plans?page=0&size=50&status=DISPATCHED` returns a bounded page array. Size is capped at 100. Drivers receive assigned plans only. Direct access to another driver's record returns 404. Coordinator can create, assign, dispatch, cancel and complete. Managers retain dispatch and overload-control authority.
- `GET /api/v1/analytics/workspace?from=YYYY-MM-DD&to=YYYY-MM-DD` returns period series and current snapshots. `detailed` includes customer and supplier rankings, receipt value, stock and transfer activity, invoice composition and delivery outcomes. Workspace access is Admin/Manager.
- `GET/POST /api/v1/assistant/conversations`, `GET/PATCH/DELETE /api/v1/assistant/conversations/{id}` and `POST /api/v1/assistant/conversations/{id}/messages` are owner-scoped. Send `{"requestId":"<UUID>","text":"..." }` and reuse the request ID for a transport replay. Retry a saved failure with `POST /api/v1/assistant/conversations/{id}/messages/{requestId}/retry`. A duplicate with different text returns HTTP 409. HTTP 429 provides `Retry-After`. Replies include provenance, request identifier and lifecycle state where available.
- Standalone KPI and demand responses include `source`. Saved scenario responses include `aiSummarySource`. Demand insight returns `truncated` when only the first 40 product–warehouse pairs were sent to the AI service.
- Invoice detail provides recent recorded allocation entries to Manager and Finance. Assigned Sales Reps retain invoice balance access without payment-history entries.
- Registration limits valid submissions by network peer. HTTP 429 provides `Retry-After`. Server-controlled Sales Rep assignment is unchanged.

The AI service routes are protected by a service Bearer token outside development/test. Their payloads are feature-specific and strict; see `AI-Service/API_CONTRACT.md`. No endpoint should be considered end-to-end verified based on compilation alone.


## Phase 3.0-A runtime contract

The Phase 3.0-A authorization matrix maps each resource to its persisted authority and verification. Browser controls mirror server decisions. A detail or command outside record scope returns 404 and collection scope is applied before counting or paging. Functional-role denials return 403. Invalid workflow state and stale reviews return 409.

- Warehouse setup uses PUT /warehouses/{id}/primary-manager, POST /warehouses/{id}/assignments, POST /warehouses/{id}/assignments/{assignmentId}/revoke, and PUT /warehouses/{id}/operational-status. GET /warehouses/{id}/assignments returns history to Admin. Primary replacement includes expectedAssignmentId. All changes require a reason. GET /warehouses/assigned supports scoped selectors. GET /warehouses/operational-options returns minimal identifiers and labels to eligible workflows.
- Purchasing POSTs /purchase-orders/{id}/receiving-plans with expectedRevision, optional defaultWarehouseId, a reason and explicit lineId, warehouseId and quantity allocations. A line without explicit rows uses the default for the outstanding quantity. Original plan approval accompanies commercial PO approval. Existing open POs require independent review through POST /purchase-orders/{id}/receiving-plans/{revisionId}/approve. GET /purchase-orders/{id}/receiving-balances returns authorized remaining allocations. Receipt draft/post requires assigned operational Warehouse authority and an active allocation.
- POST /inventory/adjustments creates a pending review ID. GET /inventory/adjustments returns visible pending requests and canApprove. POST /inventory/adjustments/{id}/approve posts once through the independent primary at the site. Stock transfers return allowedActions. Dispatch and receipt are separate. Direct transfer post is held.
- Sales-only inventory balance requests require both productId and an operational warehouseId and return the product, site and available quantity. The order workflow derives promise warnings from its own lines. Inventory movement sorting uses createdAt (or another supported entity field) and a stable ID fallback.
- Assistant history requires current account and context entitlement. Scope applies to planning and operational reports before provider submission. Requests for unauthorized warehouse data produce empty authorized collections or an authorization response as appropriate.


### V33 delivery safety contract

Vehicle records accept optional volumeCapacityM3. Existing records can still be read without it. Dispatch requires it and a positive kg capacity. Product catalog records expose dispatchDimensionsVerified. Catalog edits must expressly confirm positive kg and m3 per base unit for dispatch use. POST /delivery-plans/{id}/dispatch requires a scoped coordinator and uses the actual posted fulfilment, locked measurements and current vehicle capacity. Legacy override fields have no effect. Missing verification or an exceeded limit returns 409.
