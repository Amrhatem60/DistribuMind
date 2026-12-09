# DistribuMind Phase 3 workflows and RBAC

[Shared evidence and rule status](DISTRIBUMIND_FULL_BUSINESS_AUDIT.md) · [Acceptance gates](DISTRIBUMIND_PHASE3_ACCEPTANCE_TEST_PLAN.md). Proposed workflow states require the documented owner decisions. Existing routes remain evidence in the audit.

| Workflow and owners | Current path and breaks | Proposed normal and exception flow, controls and accounting | Tests |
|---|---|---|---|
| Procure-to-pay. Purchasing, Manager, receiving staff and Finance | M03/M04. Supplier→PO→approval→receipt and AVCO exist. Requisition, formal inspection queue, vendor liability and payment are gaps. | Requisition optional pending demand validation. Active vendor and priced/UOM-validated lines → submitted → independent approval → receipt draft → accepted/rejected → post → partial/received → controlled closure. Model physical, accepted and rejected separately. Unapproved, late, overreceived, disputed or rejected items route to owner. Procurement owns PO and receipt; Inventory owns valued posting; an approved external AP interface may reconcile PO, net acceptance and bill, with no automatic supplier debt rewrite. | T03, T04 |
| Order-to-cash. Sales, warehouse, Delivery, Finance | M07–M11. Price/credit, reservation, partial issue, fully fulfilled delivery planning, invoices and allocation present. | Draft→confirmed after scope, price, credit and supply → dated promise/reservation → pick→pack→dispatch→delivery attempt → control-transfer evidence where policy requires → invoice → allocation/collection. Cancel commits before dispatch, hold short picks, get consent for alternate terms. Sales owns commitment, Inventory owns issues, Delivery owns custody and Finance owns billing/AR. | T02, T05, T06, T07 |
| Transfer. Source and destination managers/staff | M06. Global roles, legacy direct post, staged full receipt. | Request→source approves→reservation→pick→dispatch→in transit→destination receives and inspects→closed or discrepancy. Hold short/damaged quantity under explicit transit/exception custody until authorized correction or return. Inventory owns value and quantity at all stages. No sales or revenue posting. | T01, T04 |
| Customer returns. Sales, receiving warehouse, Finance | M10. Linked invoice→inspect→credit approval→restock. | Request→authorize→physical receipt in quarantine→inspect→disposition→approved restock/disposal/return to customer→linked credit or separately approved refund. Cap cumulative eligible delivered/invoiced quantities under lock, preserve captured cost and original net sales value; review tax and rounding policies before posting. | T06 |
| Receipt correction vs supplier return. Warehouse, Purchasing, Finance | M04/M05. Generic adjustment only. | For error, submit correction referencing original receipt line; authorize independently, then check dependent transactions and bill state. Reverse only controlled simple cases atomically. Others held for Finance reconciliation. For physical supplier return, authorize with vendor, stage goods, dispatch physically at approved inventory cost and reconcile vendor credit independently. | T03 |
| Inventory count/adjustment. Warehouse and Finance | M05. Direct audited adjustment. | Count observed and expected quantities at a cutoff, investigate movement variance, approve separately, post linked adjustment. Recount if snapshot stale. No balance effect before durable posting. Finance reviews material valuation. | T03 |
| Delivery. Coordinator, Warehouse, driver, Finance | M11. Plan full order→assign→dispatch→pending stop outcome→complete. | Book driver/vehicle by interval, validate eligibility, units, windows and capacity. Warehouse hands off exact shipment quantities; driver records immutable outcomes. Failure routes to new attempt, reschedule or verified return. Close after custody reconciles and record trip/stop costs. Lost/damaged load needs exception disposition, with any financial adjustment separately approved. | T07 |
| Planning and decision support. Planning, Purchasing, Manager, Finance | M12–M15. Issue proxy, snapshot analysis, six deterministic scenarios and advisory explanation. | Authorized event extraction→demand quality review→baseline and backtest→forecast→replenishment options→cash/inventory scenarios→explanation→human decision. Held when sample unavailable; data-quality alert or manual plan. Planning owns versions, operational modules own writes. | T08–T11 |

```mermaid
stateDiagram-v2
    [*] --> Reserved
    Reserved --> Picking
    Picking --> ShortPick
    ShortPick --> Picking: approved remainder
    ShortPick --> Released: unfilled remainder only
    Picking --> Picked
    Picked --> Packing
    Packing --> Ready
    Ready --> Dispatched: inventory issue and custody
    Reserved --> Released: cancel before issue
    Dispatched --> Delivered
    Dispatched --> FailedAttempt
    FailedAttempt --> Dispatched: new attempt
    FailedAttempt --> ReturnInCustody
    ReturnInCustody --> Quarantine: verified receipt
```

## Role and record policy

Allow an action only when the account is active, has the action permission and meets all record, warehouse, state and relationship checks. User identity and scope come from authenticated context. A record UUID, warehouse query filter or visible menu supplies no authority. Combined roles are evaluated per action with duty separation enforced across all roles. Cross-warehouse requests disclose only explicitly authorized counterpart details. Exports, counts, charts, AI inputs and history use the same scope. Record denial behavior must be consistent across list, detail and action. E01 and S13 underpin the controls.

| Actor | Allowed within assigned purpose | Warehouse boundary |
|---|---|---|
| Admin | Identity, explicit role and assignment administration, audit/oversight where approved | Cross-warehouse read under oversight permission. Posting needs a separate authorized operational assignment. |
| Scoped Warehouse Manager | Approve source releases/corrections, receive destination work, assign staff, oversee queue | One primary per operational warehouse. May manage several. Cannot approve own request. |
| Warehouse staff | Receive, count, inspect, pick, pack and dispatch with action permissions | Only explicitly assigned warehouse; source issue and destination acceptance are separate. |
| Global Manager | Approved cross-warehouse oversight, commercial approval where granted | Global reporting permission separate from local stock action. |
| Purchasing | Supplier and PO operations, replenish proposals, assigned procurement visibility | Warehouse planning view restricted by business scope. No receipt posting by Purchasing permission alone. |
| Sales Rep | Assigned customers and orders, pricing/stock promise view, collect customer consent | Expose sellable quantity or promise result under policy. No operations access. |
| Finance | AR, financial valuations, independent corrections and approved ledger reports | Finance scope explicit, with approved enterprise-wide analysis when assigned. |
| DELIVERY_COORDINATOR | Fleet and authorized shipment planning, dispatch coordination, retries/recovery | Assigned facility/operational scope. Driver mutation separate. |
| DELIVERY | Assigned stops and outcomes only | Driver sees minimum exact assigned shipment data, including after reassignment rules are evaluated. |
| Temporary delegate | Specified actions within verified principal scope and dates | Half-open expiry, explicit revoke, no privilege expansion/self-approval or implicit chaining. |

Existing accounts retain V26 grants. Proposed activation sets explicit primary manager and membership, checks assignment eligibility, logs effective dates, and monitors unassigned warehouse count. Legacy operational records remain available to approved oversight and retain their original IDs and actor history. New scoped release for unassigned sites is held. Before going live, approve a controlled legacy in-flight reconciliation exception with expiry and a named reviewer.

## Operator experience

Use a warehouse selector limited to memberships, with a work queue for receipts, outbound tasks, destination receipts and exceptions. Show source/destination, expected/actual, blocking reason, next action, assignee and aging. On narrow screens surface action and exception before reference detail. Confirm high-impact writes with quantity/value and selected scope. Retain input after timeout and show the operation outcome before retry. Use existing dialogs and feedback, keyboard return focus, live status messages and data tables for charts. Finance views display cost/rate provenance and missing inputs. The driver workspace shows assigned stops and a reason-required failure action. Assistant shows evidence dates, provenance, uncertainty and fallback while read-only business cards remain usable. Validate with S24 and T09/T11.

