# Project Overview & Discovery

> Project idea, problem, vision, target users, assumptions, scope baseline and discovery questionnaire.

**Source:** `project-documentation.pdf`, pages 4–7. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 4

01 · Executive Overview & Baseline                                                                                                                 DistribuMind · Project Documentation




 The project is a Wholesale & Distribution ERP that supports a company buying goods in bulk from suppliers, storing products across one or more warehouses, selling to
 business customers at wholesale prices, managing customer credit, and delivering orders through sales representatives and delivery operations.

 The system also includes a Decision Intelligence layer. It uses operational and financial data to help managers compare outcomes before or after decisions — for
 example opening a warehouse, changing wholesale prices, increasing purchase quantities, extending customer credit, or adding delivery vehicles. An AI service
 (Claude API) explains the results in plain language.

 Agreed feature baseline
  Business area                          Included features
  Purchasing & suppliers                 Bulk Purchasing; Supplier Management; Purchase Orders
  Inventory & warehouses                 Warehouse Management; Multiple Warehouses; Stock Transfer; Stock Alerts & Reorder Levels
  Sales & customers                      Order Management & Fulfillment; Customer Management; Customer Credit; Wholesale Pricing; Sales Representatives; Invoicing & Payment Tracking
  Distribution & delivery                Delivery Management; Route Planning; Fleet Management
  Additional operations                  Returns Management; Demand Planning; Profit & Cost Analysis
  Decision Intelligence                  Decision Analysis; KPI dashboards; What-If Scenario Simulation; AI-generated explanations


 Proposed project boundaries
 • One organization with multiple warehouses, customers, suppliers, sales representatives and delivery vehicles.
 • Business-to-business (B2B) sales; wholesale pricing and customer credit are central workflows.
 • A manager-facing dashboard and scenario tool that explain assumptions and compare estimated outcomes.
 • A responsive web application; mobile-native apps are not part of the initial scope.
 • Maps, email notifications and external accounting/payment connections are optional future integrations.






---

## Source PDF page 5

02 · Discovery Questionnaire — Completed Draft                                                                                                            DistribuMind · Project Documentation




  #     Question                             Answer

  1     What is the project idea?            A web-based ERP for wholesale and distribution businesses. It manages purchasing from suppliers, stock across warehouses, B2B customer
                                             orders, wholesale prices, credit, invoices, delivery operations and returns. It also provides decision analysis and What-If simulations.

  2     What problem does it solve?          Wholesale operations are often managed across disconnected spreadsheets or separate tools. This makes it difficult to maintain accurate stock,
                                             follow customer balances, coordinate deliveries, calculate true profitability, and understand the impact of management decisions.

  3     How is the problem handled           Assumption: smaller distributors may use spreadsheets, paper records, messaging applications and standalone accounting or inventory tools.
        today?                               Larger businesses may already use ERP software. The exact current process of the target company is TBD.

  4     Why build it now?                    The project is an opportunity to demonstrate an integrated ERP workflow and show how operational data can support evidence-based decisions,
                                             within a manageable university-project scope.

  5     Who is the primary user?             The business owner, general manager or operations manager who needs visibility across purchasing, stock, sales, credit and delivery
                                             performance.

  6     Other user types?                    System Administrator; Manager; Purchasing Officer; Warehouse Officer; Sales Representative; Accountant/Finance Officer; Delivery Coordinator.
                                             Customers and suppliers are business records; external self-service portals are out of scope initially.

  7     Market, language, currency,          Initial assumption: Egypt as demonstration market, English user interface for the academic demo, EGP as default currency. Arabic localization,
        regulations?                         tax rules, e-invoicing and statutory accounting compliance require confirmation and specialist validation.

  8     Most important result?               One reliable operational view that helps managers make better purchasing, pricing, inventory, credit and delivery decisions.

  9     How will success be measured?        Order processing time, stock accuracy, stockout frequency, on-time delivery rate, overdue receivables, return rate, gross margin visibility and
                                             scenario-to-actual comparison. Baseline targets are TBD until sample data and evaluation criteria are agreed.

  10    Top three user capabilities?         (1) Create and fulfil wholesale orders while checking stock and customer credit. (2) Purchase, receive, store and transfer stock across
                                             warehouses. (3) Review KPIs and compare What-If scenarios before approving operational changes.


  #     Question                             Answer

  11    Internal product, customer           An internal business management system for a wholesale/distribution company. It is not a public marketplace.
        product or public platform?

  12    Required integrations?               No mandatory external integration for the first release (the Claude API is used by the AI service for explanations). Optional future integrations:
                                             maps/geocoding, email, accounting software, payment gateways, barcode devices.

  13    Known deadlines, budget,             University-project time, team capacity and supervisor requirements are the primary constraints. Exact deadline and budget are TBD. Team size:
        constraints?                         6 members.

  14    What should it not do?               It should not become a full manufacturing ERP, retail POS, e-commerce marketplace, fleet telematics platform, full statutory accounting
                                             package, or autonomous AI decision-maker.

  15    Existing references or files?        The supplied ERP Types document is the reference. It describes Wholesale & Distribution ERP features including bulk purchasing,
                                             supplier/warehouse management, fulfilment, delivery, route planning, customer credit, wholesale pricing, sales representatives, stock transfer,
                                             returns and demand planning.

  16    Existing system or greenfield?       Greenfield project; build from scratch is assumed.






---

## Source PDF page 6

02 · Discovery Questionnaire — Completed Draft                                                                                                           DistribuMind · Project Documentation




  #     Question                             Answer

  17    Fixed technical decisions?           Confirmed — the team selected: React.JS, Tailwind CSS, Shadcn/UI, Recharts and Tremor (frontend); Java with Spring Boot — Spring Web,
                                             Spring Data JPA, Spring Security (backend); PostgreSQL (database); Claude API with Python / FastAPI (AI).


 Analyst notes
  Category                     Current assessment
  Confirmed facts              Wholesale & Distribution ERP domain; agreed feature set; Decision Intelligence is a core differentiator; selected technology stack; supplied ERP Types PDF is
                               the source reference.
  Assumptions                  Single-company deployment; multiple warehouses; B2B customers; EGP; English-first interface; web application; greenfield build; modular monolith.
  Open questions               Deadline, user count, tax/e-invoice requirements, route provider, barcode hardware, hosting and supervisor acceptance criteria.
  Initial risks                Scope creep; inaccurate stock/financial calculations; unclear credit rules; insufficient sample data; complex route optimization; security and role-permission
                               gaps.
  Recommendation               Deliver a focused MVP around purchasing → receiving → inventory → sales order → fulfilment → invoice/payment → delivery, then add returns, demand
                               planning and decision scenarios.






---

## Source PDF page 7

03 · Product Vision                                                                                                                          DistribuMind · Project Documentation




   Vision
   To give wholesale and distribution businesses a simple, connected way to control purchasing, inventory, customer sales, credit and delivery — while turning everyday
   operational data into clear, explainable management decisions.


 Who is this product for?
 Small and medium-sized wholesale distributors, importers and B2B suppliers that buy products in bulk, store them in warehouses and distribute them to shops or other
 companies. The initial academic implementation models one company with multiple warehouses.

 Need or problem
 Information is often fragmented across purchasing, warehouse, sales, finance and delivery activities. Managers may know that sales increased, but not whether the
 increase improved profit after discounts, delivery costs, returns and customer collection risk.

 Core value
 • Operational control: shared records for products, suppliers, customers, stock, orders, invoices and deliveries.
 • Fewer avoidable errors: stock validation, reorder alerts, credit checks and traceable transactions.
 • Commercial visibility: wholesale price lists, customer purchase history and profitability by product/order/customer.
 • Decision support: compare a proposed change with a baseline and make assumptions visible.

 Product principles
  Principle                       Design commitment
  Simplicity                      Prioritize common workflows and clear screens; avoid unnecessary enterprise complexity.
  Trust & security                Role-based access, audit history for important actions, validation and transparent calculations.
  Usability                       Consistent navigation, searchable tables, clear statuses and actionable alerts.
  Scalability                     Separate modules and layers; keep domain boundaries clear so the system can grow.
  Explainability                  Show scenario inputs, assumptions, formulas and estimated outputs rather than unexplained recommendations.


 What makes it different?
 Decision Intelligence is integrated with the ERP data. A manager can test scenarios such as changing wholesale prices, purchasing a larger quantity, adding a vehicle
 or increasing a customer's credit limit, and compare expected revenue, cost, margin, stock and delivery effects. The AI layer explains the numbers in plain language
 but never decides.

 What are we not trying to solve?
 Manufacturing production planning, consumer retail POS, online marketplace operations, advanced GPS fleet tracking, automated route optimization at enterprise
 scale, payroll, full accounting compliance and autonomous purchasing decisions.


