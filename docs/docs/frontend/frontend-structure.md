# Frontend Structure

> React application structure, navigation and frontend behavior guidelines.

**Source:** `project-documentation.pdf`, pages 24–24. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 24

08 · Frontend Layered Structure (React)                                                                                                                   DistribuMind · Project Documentation




 The frontend is a feature-oriented React application styled with Tailwind CSS and Shadcn/UI. Shared layout and UI components are reused across modules, while each
 feature owns its pages, components, API functions, hooks and validation schemas. Dashboards and charts use Recharts and Tremor.
                                                                                                     Example feature module
  Recommended folder structure                                                                       sales/
                                                                                                       pages/        SalesOrdersPage, SalesOrderDetailsPage, CreateSalesOrderPage
  frontend/
                                                                                                       components/   OrderForm, OrderItemsTable, OrderStatusBadge
   src/
                                                                                                       api/          sales-orders.api.js
    app/        App.jsx, router, providers, layouts
                                                                                                       hooks/        useSalesOrders, useCreateSalesOrder
    assets/
                                                                                                       schemas/      sales-order.schema.js
    components/
                                                                                                       index.js
     ui/             shadcn/ui primitives (button, input, dialog, table, badge)
     data-display/ KPI cards (Tremor), charts (Recharts), empty states
     forms/                                                                                          Frontend behavior guidelines
    features/
     auth/ dashboard/ catalog/ suppliers/ procurement/                                               • Use route guards for user experience, but always enforce permissions in the backend.
     warehouses/ inventory/ customers/ pricing/ sales/                                               • Use server-side pagination, filtering and sorting for large lists.
     finance/ delivery/ returns/ planning/
     analytics/ (profitability, scenarios)                                                           • Display loading, empty, validation, success and failure states for every workflow.
    hooks/ services/(api-client.js, auth-storage.js)                                                 • Show document status and available actions clearly; do not expose invalid transitions.
    store/ utils/ styles/
   public/ tailwind.config.js package.json                                                           • Keep calculations displayed in the UI sourced from the API — not duplicated ad hoc.

 Main application navigation
  Navigation group                       Screens
  Overview                               Dashboard; alerts; KPI summary.
  Master Data                            Products; categories; suppliers; customers; warehouses; vehicles; users.
  Purchasing                             Purchase orders; goods receipts; supplier history.
  Inventory                              Stock by warehouse; stock movements; transfers; reorder alerts.
  Sales                                  Price lists; sales orders; fulfilment; sales representative views.
  Finance                                Invoices; payments; customer balances; credit exposure.
  Distribution                           Delivery plans; route stops; vehicle assignment; delivery status.
  Returns                                Return requests; inspection; disposition; credit adjustment reference.
  Planning & Intelligence                Demand planning; profitability; KPI dashboard; What-If scenarios with AI explanation.
  Administration                         Users; roles; audit log; system settings.



