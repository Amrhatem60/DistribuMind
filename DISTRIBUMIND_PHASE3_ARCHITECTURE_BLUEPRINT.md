# DistribuMind Phase 3 architecture blueprint

[Audit evidence](DISTRIBUMIND_FULL_BUSINESS_AUDIT.md) · [Data model](DISTRIBUMIND_PHASE3_DATABASE_DESIGN.md) · [Workflows and authorization](DISTRIBUMIND_PHASE3_WORKFLOW_AND_RBAC.md)

## Current and proposed boundaries

The baseline is React → Spring MVC/Security and application services → PostgreSQL via JPA/JDBC/Flyway. Spring calls independently deployed FastAPI for read-only explanations. E05's proposed architecture and observed implementation align on separate AI and backend ownership. V11 onward combines JPA and SQL. Some use cases call other modules' concrete services, such as Sales to Finance credit and Delivery to Sales. Retain local transactions while replacing these dependencies where they interfere with ownership or lock ordering.

```mermaid
flowchart LR
    UI[React role workspaces] --> API[Spring REST and authorization]
    API --> CMD[Domain commands and approval]
    API --> READ[Scoped query and calculation services]
    CMD --> DB[(PostgreSQL)]
    DB --> READ
    READ --> CTX[Authorized context builder]
    CTX --> AI[Private FastAPI]
    AI --> CTX
    CTX --> VALID[Validated narrative and metric references]
    VALID --> API
```

| Domain | Authoritative services, reads and external boundaries |
|---|---|
| Identity and work | Identity owns users/roles/session lifecycle. Warehouse organization owns memberships, delegation and work assignment. Shared authorization evaluates principal, action, scope, workflow state and ownership within the use case. Audit persists actor, scope and outcome. |
| Inventory and procurement | Inventory publishes operations, balances, lots, movement costs and custody. PO orchestration validates source PO/receipt and invokes Inventory in one local transaction. Supplier liability is an external reference unless AP separately approved. |
| Sales and allocation | Sales owns commitments, terms, price/discount snapshots and customer consent. Allocation proposes eligible plans against scoped available stock and dated supply. Commit rechecks policy, stock versions, customer credit and constraints with one idempotent transaction. |
| Fulfilment and logistics | Fulfilment owns pick/pack and issue; transition to Delivery requires verified handoff. Delivery owns bookings/stops/attempts/proof and recovery; calls Inventory for warehouse restock under separate accepted receipt. |
| Finance and analytics | Finance owns billing eligibility, AR, effective posting events and captured value policy. Metrics are versioned deterministic reads. Cash projection consumes dated verified/estimated inputs and publishes completeness. No general ledger requirement at this milestone. |
| Planning, scenarios and AI | Planning produces demand observation/forecast/replenishment snapshots. Scenario engine consumes same read contracts and saves inputs, formula versions and results. Assistant explains only authorized results and must not approve, post or choose binding actions. |

## Proposed API and data flow

Use the existing `/api/v1` namespace. Additive proposal names are indicative. Each list uses explicit authorized filter and pagination, details resolve scope at query or service boundary, and sensitive mutations enforce current authorization and approval. Write contracts carry stable operation key, expected version where appropriate, structured reason and relevant quantity/units. Return authoritative state, structured validation errors, conflict/retry classification and correlation ID. Preserve existing documented callers during transition, then remove bypass paths under the compatibility decision.

| Interface | Input and outcome |
|---|---|
| `GET /warehouses/{id}/work`, `POST /work-items/{id}/assign` | Authorized open work with aging and current owner; verified eligible assignee and assignment history. |
| `POST /goods-receipts/{id}/corrections`, `POST /inventory/counts/{id}/post` | Prior line/version, quantity, reason and approval reference. Return posted compensation or Finance exception. |
| `POST /sales-orders/{id}/allocation-options`, `POST /sales-orders/{id}/reserve` | Decision snapshot, deadline, customer choices and version. Return feasible alternatives and reason codes; reserve only when current versions/consent and quantities reconcile. |
| `POST /shipments/{id}/{pick,pack,dispatch}`, `POST /delivery-stops/{id}/attempts` | Capture actual quantities/status, custody evidence and idempotency. Issue once at dispatch and route failed custody through authorized work. |
| `GET /finance/aging?asOf=...`, `POST /cash-projections`, `POST /scenario-runs` | Exact period, assumptions and source versions. Controlled input data, completeness and immutable advisory output. |
| `GET /metrics/{id}`, existing assistant endpoint family | Metric values and data cutoffs; owner/scope access checked on send, retry, and read. Unavailable data and stale context reported explicitly. |

## AI explanation lifecycle

1. Spring authenticates, checks ownership and current data grants, and selects typed read-only facts under warehouse/customer/job permissions. Assign stable references, snapshot cutoffs, formula version and completeness. Avoid raw PII and text beyond task purpose. Apply data size, timeout and quota budgets.
2. Claim application request under short transaction. Send a bounded internal envelope after commit. Separate trusted instructions, question and supplied data (S23). Restrict service ingress and authenticate backend; no tool execution or database access. Log request metadata with redaction and retention limits.
3. Require versioned response with claim text, supplied metric IDs, provenance, uncertainty, alternatives and requested human review. Validate schema and known metric references. Keep deterministic values directly rendered from backend, and reject or mark unsupported narrative. Typed links and text limits are controls for display. Evaluate prompt injection resistance with benign sentinel data.
4. Finalize only current owned attempt, audit provider/model/version/time, and retain clear mock/local/unknown labels. Retry with expiry and bounded budget. Provider error leaves authoritative metrics available. Deletion must not reset quota. Permission loss blocks replay disclosure and historical context visibility. Align retention with owner decisions.

## Architecture decisions

| ADR | Proposed direction and trade-off | Selection gate |
|---|---|---|
| ADR-01 | Keep modular monolith and stateless AI. Local atomic writes and simpler operation outweigh independently scaling individual business domains at demo scale. | Review growth with measured queries and latency before service extraction. |
| ADR-02 | Keep ledger and authoritative projections transactional; use an outbox only where asynchronous consumers are required. | T02–T07 prove rollback/idempotency. Approve event schema before adoption. |
| ADR-03 | Centralize policy evaluation and apply SQL predicates prior to paging. Reduces inconsistent authorization; requires audit of all current entry points. | T01 and T11, including combined roles and AI scope. |
| ADR-04 | Deterministic engines with versioned inputs/outputs; AI as private explanation service. Model error reduces explanation quality while authoritative records stay consistent. | T08/T10/T11. |
| ADR-05 | Restrict finance to operational subledger/analysis with reconciliation/export; full GL/AP or statutory endpoints need separate work. | D03/D06/D08 and S16/S17/S22/S25. |
| ADR-06 | Manual/scoped decision flows first. Enable heuristic and optimized routing/forecasting only on validated data and measured uplift. | S11/S12/S20, T07/T08. |

## Architecture alignment with the product extensions

The following boundaries apply to future specifications in the [approved backlog](DISTRIBUMIND_PRODUCT_REQUIREMENTS_BACKLOG.md). Established commands and policies remain unchanged.

| Boundary | Future contract and review |
|---|---|
| Personnel, organization and fleet | Keep personnel and job records distinct from login accounts and role grants. Vehicle registration, eligibility and telemetry are separate from actual delivery state. Provider integration needs technical, security and commercial review. |
| Document issuing and verification | Authorized source events own document issuance. Store issued data/template/branding snapshots, stable references and audit. Enforce role and field scope on document reads, bulk output and QR verification. |
| BI, optimization and executive views | Reuse versioned authorized inputs. Solver owns formulation execution and result status, with independent reproducibility evidence. Dashboards and exports consume scoped results. AI may assist formulation and explain recorded results. |
| Future AI execution | Current BR-AI-001?003 and ADR-04 govern advisory behavior. Before Execute, require reviewed policy evolution and a separately specified command gateway. Existing business services remain authoritative for permissions, approvals, idempotency and latest-state validation. Scheduled and batch actions use the same controls. |
| Approval and settings | Shared approval presentation links to the owning operation. Policy settings cannot disable mandatory security or operational safety checks. |
