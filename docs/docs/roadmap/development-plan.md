# Development Plan & Roadmap

> Recommended phases, dependencies, sequencing and delivery plan from the source document.

**Source:** `project-documentation.pdf`, pages 48–50. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 48

13 · Development Plan & Roadmap                                                                                                        DistribuMind · Project Documentation




 This plan answers “where do we start, then what?”. It orders the features so that every step builds on the previous one and ends with a working, demonstrable
 workflow. The timeline assumes 14 weeks and 6 team members; the real deadline is still TBD, so stretch or compress the weeks proportionally.




   Golden rules for the order
   1) Foundation first — nothing else works without login, roles and the database. 2) Master data before transactions — you cannot sell a product that does not exist. 3)
   Follow the money/stock flow: purchase → receive → stock → sell → invoice → pay → deliver → return. 4) Analytics and AI last — they need real data to calculate. 5)
   After every phase there is a working demo and the frontend and backend are merged.






---

## Source PDF page 49

13 · Development Plan & Roadmap                                                                                                                            DistribuMind · Project Documentation




 Feature build order (finish each before starting the next)
  Step      Feature to finish                                                       Requirements             Why now
  1         Project setup: repos, Docker Compose, PostgreSQL + Flyway V1,           —                        Everyone needs the same environment and the API contract before coding.
            Swagger, CI, UI kit
  2         Login, users, roles, route guards, base layout                          FR-001                   All other features depend on authentication and permissions.
  3         Master data: products, categories, units, suppliers, warehouses,        FR-002, 003, 006, 010,   Transactions reference these records.
            customers, vehicles                                                     018
  4         Purchase orders (create, submit, approve, cancel)                       FR-004                   Start of the stock flow.
  5         Goods receipt + stock ledger + stock balances                           FR-005, 007              Stock must exist before anything can be sold.
  6         Stock transfers + reorder levels + low-stock alerts                     FR-008, 009              Completes the inventory module.
  7         Wholesale price lists (and customer-specific prices)                    FR-011                   Orders need prices.
  8         Sales orders + credit limit check (warn / override)                     FR-012, 014              Core B2B workflow.
  9         Order fulfilment (reserve and issue stock)                              FR-013                   Orders reduce stock.
  10        Invoices, payments and allocation, receivables                          FR-015, 016              Milestone: order-to-cash works end to end.
  11        Returns, restock/disposition and credit notes                           FR-020                   Needs sales + invoices.
  12        Delivery plans, stops, vehicle capacity, delivery status                FR-017, 019              Needs fulfilled orders.
  13        Audit events and in-app notifications (UI screens)                      FR-025                   Infrastructure starts in step 2; screens finish here.
  14        KPI dashboard and profitability                                         FR-022, 023              Needs real posted data.
  15        Demand planning (historical average, method shown)                      FR-021                   Needs sales history.
  16        What-If scenario engine + comparison screen                             FR-024                   Needs KPI baseline.
  17        AI service (FastAPI + Claude) and “Explain” button                      FR-026                   Needs scenario results to explain.
  18        Stabilization: tests, security review, seed data, demo, docs            NFR-01…11                Final polish and rehearsal.






---

## Source PDF page 50

13 · Development Plan (phases)                                                                                                                                                DistribuMind · Project Documentation




 Phase details — who does what
  Phase               Backend & Database                                 Frontend                                      AI                               Exit criteria (done when…)
  0 · Setup           Create repo + Spring Boot skeleton; Docker         Vite/React project; Tailwind + Shadcn/UI;     FastAPI skeleton; /health;       Everyone can run the whole stack with one command; ERD
  W1                  Compose with PostgreSQL; Flyway V1 from            folder structure; design tokens; mock data    Claude API key test call in a    approved; open decisions (auth, costing, credit policy)
                      the ERD; seed script outline; Swagger; Git         layer from OpenAPI.                           sandbox.                         answered.
                      workflow and CI.
  1 · Foundation      User/role entities, Spring Security + JWT,         Login page, layout (sidebar, topbar), route   Define request/response          User can sign in; each role sees only its menus; protected
  W2–3                @PreAuthorize, error handler, audit listener,      guards, API client with token,                schemas (JSON) for the 3 AI      endpoints reject other roles.
                      pagination helpers.                                table/form/status components.                 endpoints with the backend
                                                                                                                       team.
  2 · Master data     CRUD + search + validation for products,           Master-data list/detail/form screens with     Prepare prompt drafts and        Validated CRUD works for all master records; duplicates
  W3–4                categories, units, suppliers, warehouses,          search, pagination, active/inactive.          sample payloads for scenario     rejected.
                      customers, vehicles, users.                                                                      explanations.
  3·                  PO workflow, goods receipt posting,                PO screens, goods receipt, stock by           Implement prompt builder +       Receipts and transfers update stock atomically; low-stock alert
  Procurement &       stock_movements ledger, stock_balances,            warehouse, movements, transfers, alerts       Claude client with mocked        appears; ledger reconciles with balances.
  Inventory           transfers, reorder rules and alerts,               list.                                         tests.
  W5–6                adjustments.
  4 · Sales, Credit   Price resolution, sales order                      Price list screens, order form with           Add guardrails (no personal      End-to-end order-to-cash demo passes; overselling impossible;
  & Finance           confirm/cancel/fulfil, credit policy + override,   stock/credit warnings, fulfilment screen,     data, timeout, fallback text).   invoice balance correct.
  W7–9                invoices, payments, allocations, receivables.      invoices, payments, customer balance.
  5 · Delivery &      Delivery plans/stops/capacity check, status        Delivery planning screen (stop order,         Integration test of AI client    Completed deliveries and returns are traceable to orders and
  Returns             transitions, returns, inspection, restock,         vehicle), status updates, returns screens.    from Spring Boot                 invoices.
  W10–11              credit notes.                                                                                    (AiServiceClient) in Docker
                                                                                                                       network.
  6 · Analytics &     KPI queries, profitability (costing method),       Dashboard (Tremor KPI cards + Recharts),      /ai/summarize-kpis and           Each KPI shows its definition; dashboard filters by date and
  Demand              demand plan generator, analytics endpoints,        profitability tables, demand planning         /ai/demand-insights.             warehouse.
  W10–12              read models.                                       page, filters.
  7 · What-If + AI    Scenario engine with versioned formulas;           Scenario wizard, baseline-vs-scenario         /ai/explain-scenario complete;   Same inputs give the same numbers; AI text is labelled;
  W11–13              snapshot; results table; /scenarios/{id}/run       comparison charts, assumptions and            prompt tuning; evaluation        scenario works when AI is down.
                      and /explain; store explanation.                   limitations panel, AI explanation card.       with sample scenarios.
  8 · Stabilization   Backend tests, security review,                    UI tests, responsive check, empty/error       Final AI evaluation and          Critical workflows pass acceptance tests; demo story
  W14                 backup/restore test, performance check,            states, user guide screenshots.               fallback checks.                 rehearsed; documentation and presentation ready.
                      seed data.


 Working agreements
 • API first: backend publishes the OpenAPI contract for a feature before implementing it, so the frontend can build against mocks in parallel.
 • Definition of done: feature works end to end in the UI, has validation + permission checks, unit/integration tests for its business rules, and is demonstrated in the weekly
    demo.
 • Git & rhythm: short-lived feature branches and pull requests with a reviewer from another sub-team; planning on day 1, mid-week sync, demo + retrospective at week end.
 • Scope control: “Should/Could” requirements start only after all “Must” requirements of the phase are done. If a phase slips, drop FR-021 (demand planning) and route polish
    first — never order-to-cash or the What-If core.


