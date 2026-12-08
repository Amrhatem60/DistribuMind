# DistribuMind analytics metrics

The ADMIN/MANAGER dashboard fetches its overview and `GET /api/v1/analytics/workspace?from=YYYY-MM-DD&to=YYYY-MM-DD` from Spring. Both dates are inclusive and the endpoint accepts up to 367 calendar days. Snapshot measures use the current database state, with aging measured against the current date in Cairo. Charts expose expandable data tables and distinguish loading, empty results and request failure.

| Measure | ERP source and definition |
| --- | --- |
| Invoiced sales and invoice count | Invoice totals in issued, unpaid, partially paid, paid or overdue states, grouped by issue date. Drafts and voids are excluded. The figure is gross invoiced sales before return credits. |
| Recorded collections | Sum of recorded payments by payment date. Shown independently from invoiced sales. |
| Procurement activity | Purchase-order records by order date and posted receipts by received date. These are independent series and do not imply receipt conversion. |
| Delivery activity | Delivered stops with a delivery timestamp on completed plans, grouped by the plan's scheduled date. This series does not establish on-time performance. |
| Order-status breakdown | Current sales and purchase statuses for orders with an order date in the selected period. |
| Products and categories | Up to eight distinct product or category records by net line totals on issued invoices in the period. Groups and ties are resolved using stable record IDs. Excludes return credits. |
| Receivable aging | Positive invoice balance after recorded allocations and approved credits, grouped as current, 1–30, 31–60, 61–90 or over 90 overdue days. Amount due today is current. |
| Inventory valuation | Current quantity multiplied by known warehouse average cost. Positive-quantity balances without known cost are reported separately. |
| Stocked products by warehouse | Count of positive-quantity product balances per warehouse, up to 12 warehouse rows. Only warehouses with balance records are present. |
| Pending sales orders | Current count of draft, confirmed and partially fulfilled orders. |
| Demand comparison | The rows returned by demand planning and included in the current view. Issue-out movement quantities are a proxy, displayed alongside actual invoiced quantities. |
| What-If comparison | Comparison uses the saved ERP baseline and scenario output. Unsupported estimates remain unavailable. |

| Phase 2.1 measure | Definition and period |
| --- | --- |
| Customer performance | Sum of issued invoice totals before return credits by customer ID and issue date. Two records with the same display name remain separate. |
| Supplier performance and purchase receipt value | Sum of accepted, posted receipt line quantity times purchase order unit cost, rounded to two currency decimals for display. Group by supplier ID or receipt date. This measures received goods value. Supplier cash disbursements are outside this measure. |
| Inventory value by category | Current positive stock quantity times known weighted-average cost, grouped by category ID. Unknown-cost balances are excluded and surfaced by the inventory valuation KPI. |
| Stock movement trends | Inbound and outbound ledger entry counts from the sign of quantity delta, grouped by Egypt-local ledger creation date. Counts avoid combining physical quantities measured in incompatible units. |
| Transfer trends | Number of posted transfers by Egypt-local `posted_at`. In-transit records remain in the operational transfer history. |
| Invoice composition | For invoices issued in the period, show applied recorded payments, approved credits applied to the remaining value, and current outstanding value. Allocations and credits use their current status. This does not reconstruct a past aging snapshot. |
| Delivery outcomes | Delivered, failed and pending stops on dispatched or completed plans grouped by their plan's scheduled date. Delivered share is interpretable against the reported outcome counts. Road time and fleet availability are unavailable. |
| Recent invoice payment allocations | Up to 100 recorded payment allocations for the invoice, ordered by payment date and ID, available to Manager and Finance on the invoice detail. |

Daily charts with observed data render the full selected calendar including dates with zero matching events. A wholly empty series has an empty state. Snapshot values remain clearly identified. Currency is EGP in the academic demo.

See [assistant integration](DISTRIBUMIND_AI_INTEGRATION_GUIDE.md) for the separate conversational snapshot.
