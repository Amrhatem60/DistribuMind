# Decision Intelligence: What-If + AI

## Implemented model version 1.0.0

The comparison records the selected date range, source snapshot, entered assumptions and metrics. Reopening a scenario uses the saved snapshot. Percentage change is undefined when the baseline is zero. An AI explanation uses only these calculated metrics and the model's assumptions and limitations.

| Model | Baseline | Deterministic comparison |
|---|---|---|
| New warehouse | Posted receipt activity in the selected period | Additional setup and recurring rent over the entered number of months |
| Wholesale price change | Product quantities and amounts from issued invoices, and captured fulfilment costs when available | Entered price and volume change determine revenue and estimated gross profit |
| Larger purchase | Current warehouse balance and known weighted-average cost, with posted receipts for the selected period | Compare purchase spend, resulting stock units and weighted-average cost under both purchase assumptions |
| Additional vehicles | Current registered active kilogram capacity, with delivered stop count from completed plans | Add the entered vehicle capacity and incremental monthly cost |
| Increase customer credit | Current unpaid invoice balances and uninvoiced confirmed commitments | Compare credit limit, exposure and remaining headroom with the entered sales assumption |
| Supplier change | Accepted receipt quantities, purchasing costs and receipt lead time in the selected period | Compare unit cost, spend at the same entered quantity and lead time |

The models leave unsupported probability estimates unavailable, including stockout, overdue and on-time probability. These results are decision support and never write to operating records.

> Scenario types, calculation/AI flow, AI endpoints, KPI formulas and limitations.

**Source:** `project-documentation.pdf`, pages 44–46. This file is an organized extraction, not a replacement for the source PDF.


---

## Source PDF page 44

11 · Decision Intelligence Design                                                                                                                           DistribuMind · Project Documentation




 The Decision Intelligence module is deterministic and explainable: formulas compute the numbers in Spring Boot. The AI service (FastAPI + Claude API) only turns
 those results into a plain-language explanation. It should not claim to predict the future with certainty.

 11.1 Supported scenario types
  Scenario                            Inputs                                                                  Outputs to compare
  Open a new warehouse                Setup cost; rent; expected stock allocation; service area.              Delivery time estimate; handling cost; stock availability; contribution margin.
  Change wholesale prices             Products; old/new price; expected demand change assumption.             Revenue; gross profit; margin; estimated order volume.
  Buy larger quantities               Purchase quantity; unit cost tiers; holding cost; expected demand.      Purchase spend; average cost; inventory value; estimated stockout/overstock
                                                                                                              exposure.
  Add delivery vehicles               Vehicle count; acquisition/lease cost; operating cost; capacity.        Delivery capacity; cost per delivery; on-time capacity estimate.
  Increase customer credit            New credit limit; current balance; expected sales uplift; payment       Credit exposure; overdue risk indicator; estimated sales and cash collection
                                      delay assumption.                                                       impact.
  Change supplier                     Supplier unit cost; lead time; reliability assumption; quality/return   Landed cost estimate; replenishment lead time; potential service impact.
                                      assumption.






---

## Source PDF page 45

11 · Decision Intelligence Design                                                                                                                        DistribuMind · Project Documentation




 11.2 Scenario calculation & AI flow




                                                                                                        Calculation flow
                                                                                                        • Select a baseline period and relevant products/warehouses/customers.
                                                                                                        • Load the baseline metrics from posted ERP data.
                                                                                                        • Enter scenario assumptions and proposed changes.
                                                                                                        • Validate input ranges and required assumptions.
                                                                                                        • Calculate scenario metrics using versioned formulas.
                                                                                                        • Display baseline, scenario, absolute delta and percentage delta.
                                                                                                        • Save the scenario with inputs, data snapshot timestamp and explanation.

                                                                                                        AI guardrails
                                                                                                        • Spring Boot is the only caller; the AI service is internal-only.
                                                                                                        • Payload has aggregated numbers and labels — no customer personal data.
                                                                                                        • Timeout and fallback: numbers and formulas always show even if Claude is
                                                                                                          unavailable.
                                                                                                        • Output is labelled “AI-generated explanation”.
                                                                                                        • AI never writes to operational tables and never approves anything.

 11.3 AI service endpoints (proposed)
  Endpoint                                          Purpose
  POST /ai/explain-scenario                         Explain baseline vs scenario deltas and list assumptions to review.
  POST /ai/summarize-kpis                           Short narrative of the KPI dashboard for a period.
  POST /ai/demand-insights                          Explain demand-plan method and replenishment suggestion.
  GET /health                                       Liveness check for Docker Compose.






---

## Source PDF page 46

11 · Decision Intelligence Design                                                                                                       DistribuMind · Project Documentation




 11.4 Example KPI formulas
  Metric                                 Formula / note
  Net sales                              Sum of posted sales amounts less discounts and approved credits for the selected period.
  Gross profit                           Net sales − cost of goods sold.
  Gross margin %                         Gross profit ÷ net sales × 100; undefined when net sales = 0.
  Inventory value                        Sum of on-hand quantity × selected inventory unit cost.
  Stock cover days                       Available stock ÷ average daily demand; undefined when demand = 0.
  On-time delivery %                     On-time delivered stops ÷ completed delivery stops × 100.
  Receivables overdue                    Sum of outstanding invoice balances where due date is before the reporting date.

   11.5 Important limitations
   The quality of results depends on accurate costs, complete transactions and realistic assumptions. Demand changes, competitor behavior, seasonality and external
   disruptions may not be represented. Show the assumptions and avoid presenting scenario outputs — or AI explanations of them — as guaranteed outcomes.



