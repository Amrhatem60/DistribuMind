# DistribuMind Phase 3.0-A handover

## Implementation report

The phase introduces explicit warehouse membership and primary-manager terms, record-level scope, and independent approvals for selected material actions. Purchasing allocates approved physical receiving quantities by PO line and warehouse. Receiving staff can post their assigned site's outstanding quantities. Adjustments require independent local review. Transfers release from the source and post at the destination. Sales, finance, fulfilment, returns, delivery, analytics and assistant paths apply their own persisted record relationships.

- Business decisions and source evidence are in [Decisions and research](DISTRIBUMIND_PHASE3_0A_DECISIONS_AND_RESEARCH.md).
- Endpoint authority and scope are in the [Authorization matrix](DISTRIBUMIND_PHASE3_0A_AUTHORIZATION_MATRIX.md).
- Reproduced acceptance results are in the [Test matrix](DISTRIBUMIND_PHASE3_0A_TEST_MATRIX.md).
- The complete changed-file inventory and original baseline are in the [Progress checkpoint](DISTRIBUMIND_PHASE3_0A_PROGRESS.md). Existing owner documents and working-tree changes are preserved.

## Migrations

| Migration | Behavior |
|---|---|
| V29 | Adds warehouse readiness, membership and primary assignments. Existing warehouses require explicit activation. |
| V30 | Adds receiving revisions and quantities by line/site, nullable receipt revision, and operation review provenance. |
| V31 | Preserves legacy assistant conversations and requires current Manager access to their historical context. |
| V32 | Adds return requester provenance and warehouse views for invoices and returns. |

The native verification database applied V29?V32. The Docker suite recreated fresh PostgreSQL and exercised a populated V23?V32 Flyway upgrade while comparing existing rows and grants. V1?V28 migration files remain available as before. Production rollout requires the owner to select the deployment window and reconcile the operational records below.

## Verification commands and evidence

| Command | Result |
|---|---|
| Backend with DOCKER_HOST=npipe:////./pipe/docker_engine, then mvn -o "-Dmaven.repo.local=<workspace>/Backend/target/phase30a-maven" "-Dapi.version=1.44" test | 37 passed, 0 failures/errors/skips. Backend/target/phase30a-docker-final.log. |
| python -B verification/phase30a/warehouse_api.py | Guarded native PostgreSQL and HTTP verification for warehouse terms, receiving splits and races, legacy receiving, reports, mock AI and delivery separation. |
| python -B verification/phase30a/receiving_browser.py | Browser PO-to-stock workflow on Vite, Spring and PostgreSQL, plus narrow-viewport and keyboard focus checks. Uses actual JWT fixture sessions when switching roles. |
| Frontend npm.cmd run lint and npm.cmd run build -- --outDir ../artifacts/phase30a-frontend-final | Both exited 0. Final production bundle includes 2019 transformed modules. |
| git diff --check | Exited 0 after correction of changed-line whitespace. |

Browser captures are under artifacts as phase30a-warehouse-activation.png, phase30a-receiving-allocation.png, phase30a-receiving-allocation-mobile.png and phase30a-receiving-movement.png. The mock provider stayed on loopback and echoed the authorized warehouse facts received, making peer sentinel detection possible. The guard verifies the database identity, directory and port and proves the backend connection through a unique fixture account.

## Rollout and owner actions

1. Prepare the project's normal backup and recovery plan. Rehearse the migration against an isolated copy before scheduling the deployment.
2. Review warehouse catalog state and choose an eligible active Warehouse primary and the required members for each site. In Warehouses, use Assignments to record an auditable primary, membership and activation. Existing assignments, status and role grants should be checked against the intended operating model.
3. Reconcile open approved and partly received POs. Purchasing submits outstanding physical quantities by site and line. A separate commercial Manager approves the plan before further receipt. Preserve the original received and accepted quantities and original warehouse references. Check open receipt drafts against the new allocation. Recreate a draft if its allocation revision changed.
4. Inventory in-flight transfers, fulfilments, reserved orders, return inspections and delivery plans. Review each site's authority and provenance before resuming. Use the staged paths for compatible existing records. Escalate records that lack required relationships or review provenance through normal owner reconciliation. Avoid assigning invented sites or posting replacement inventory movements.
5. Verify assignments with separate Admin, Purchasing, Manager, Warehouse and peer accounts using the handover workflow. Review notices and audit history before enabling the wider rollout.

## Holds and scope

Credit and discount overrides and vehicle overload remain held when independent approval is absent. Transfers with missing release provenance remain held at dispatch. Stock review becomes stale when the balance version changes and must be requested again. Historical assistant content with unclassified provenance requires Manager access. Corrections, valuation and advanced supplier scheduling are reserved for their approved later scope.
## Operational reconciliation before activation

The owner reports a successful backup/restore at V32. Retain it and rehearse V33 on a separate disposable restore or protected clone. V33 preserves existing vehicle ratings, product measurements and historical plan/stop data. Product verification starts false, and missing vehicle volume and historical stop volume stay null. Reconcile records using source documents or direct measurements before entering any operational data. These diagnostics contain identifiers and commercially sensitive operational data. Use a restricted read-only reporting account and retain results privately.

### Owner classification

| Class | Owner action |
|---|---|
| Posted receipts, posted/cancelled transfers, completed deliveries, and completed returns | Retain original IDs, quantities, costs and evidence. Keep historical lack of measurements or plan links as unknown. |
| Active warehouse on hold | Admin identifies eligible primary and only the staff who need access, records reason and membership, verifies list and command scope, then explicitly activates. |
| Approved or partially received PO lacking a live plan | Purchasing reconciles outstanding physical quantities against actual posted history, proposes documented line/site allocation and obtains independent Manager approval. |
| Submitted PO or inspected return without review provenance | Keep held. Reconcile supporting documents and use existing authorized review/closure or replacement procedure only under owner approval. |
| Draft receipt missing a plan or bound to a superseded revision | Confirm current PO remainder and exact approved destination. Recreate a stale draft through the supported application path only after approval. Retain audit evidence and duplicate checks. |
| Open transfer | Verify source and destination, source release history and ledger handoff. Compare expected line counts and actual movements before accepting in transit. Unmatched or ambiguous movements stay held for manual reconciliation. |
| Open delivery | Verify every shipped base-unit measurement and both vehicle limits from evidence. Enter verified kg and m3 in master records. If data is unavailable or incompatible, leave the plan on hold. Choose a correctly rated vehicle or reduce the load. Capacity checks do not establish transport-law compliance. |

### Read-only V33 diagnostics

Use the following on an isolated V33 copy. Review the selected database identity first. Warehouse, review and legacy queries also work on V32, with the final capacity queries reserved for V33.

```sql
BEGIN TRANSACTION READ ONLY;
SELECT current_database(), current_user, current_setting('transaction_read_only');
SELECT version, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 5;

SELECT w.id, w.code, w.active, w.operational_active,
       count(a.user_id) FILTER (WHERE a.kind = 'PRIMARY_MANAGER') AS eligible_primaries,
       count(DISTINCT a.user_id) AS eligible_members
FROM warehouses w LEFT JOIN current_warehouse_assignments a ON a.warehouse_id = w.id
GROUP BY w.id ORDER BY w.code;

SELECT po.id, po.po_number, po.status, i.id AS line_id, i.quantity AS ordered,
       coalesce(r.received, 0) AS physically_received,
       coalesce(r.accepted, 0) AS accepted,
       i.quantity - coalesce(r.received, 0) AS physical_remainder,
       plan.id AS approved_revision, review.record_id IS NOT NULL AS submitted_review_exists
FROM purchase_orders po JOIN purchase_order_items i ON i.purchase_order_id = po.id
LEFT JOIN receiving_plans plan ON plan.purchase_order_id = po.id AND plan.state = 'ACTIVE'
LEFT JOIN operation_reviews review ON review.operation = 'PO_APPROVAL' AND review.record_id = po.id
LEFT JOIN LATERAL (
    SELECT sum(ri.received_quantity) AS received, sum(ri.accepted_quantity) AS accepted
    FROM goods_receipt_items ri JOIN goods_receipts gr ON gr.id = ri.goods_receipt_id
    WHERE ri.purchase_order_item_id = i.id AND gr.status = 'POSTED'
) r ON true
WHERE po.status IN ('SUBMITTED','APPROVED','PARTIALLY_RECEIVED')
ORDER BY po.po_number, i.id;

SELECT gr.id, gr.receipt_number, gr.status, gr.warehouse_id, gr.receiving_plan_id, p.state
FROM goods_receipts gr LEFT JOIN receiving_plans p ON p.id = gr.receiving_plan_id
WHERE gr.status = 'DRAFT' AND (p.state IS NULL OR p.state <> 'ACTIVE');

SELECT t.id, t.status, t.source_warehouse_id, t.destination_warehouse_id,
       r.approved_at,
       (SELECT count(*) FROM stock_transfer_items i WHERE i.transfer_id = t.id) AS expected_lines,
       (SELECT count(*) FROM stock_movements m
        WHERE m.reference_type = 'STOCK_TRANSFER' AND m.reference_id = t.id
          AND m.movement_type = 'TRANSFER_OUT') AS dispatched_lines
FROM stock_transfers t LEFT JOIN operation_reviews r ON r.operation = 'TRANSFER_RELEASE' AND r.record_id = t.id
WHERE t.status IN ('DRAFT','IN_TRANSIT');

SELECT r.id, r.return_number, r.status, r.requested_by,
       x.record_id IS NOT NULL AS credit_review_exists
FROM returns r LEFT JOIN operation_reviews x ON x.operation = 'RETURN_CREDIT' AND x.record_id = r.id
WHERE r.status IN ('REQUESTED','INSPECTED','APPROVED');

SELECT id, registration_number, capacity, capacity_unit, volume_capacity_m3
FROM vehicles
WHERE is_active AND (lower(capacity_unit) <> 'kg' OR capacity <= 0 OR volume_capacity_m3 IS NULL);

SELECT DISTINCT dp.id, dp.plan_number, p.sku, p.weight, p.volume, p.dispatch_dimensions_verified
FROM delivery_plans dp JOIN delivery_stops ds ON ds.plan_id = dp.id
JOIN fulfilments f ON f.sales_order_id = ds.sales_order_id AND f.status = 'POSTED'
JOIN fulfilment_items fi ON fi.fulfilment_id = f.id JOIN products p ON p.id = fi.product_id
WHERE dp.status IN ('DRAFT','PLANNED','ASSIGNED')
  AND NOT p.dispatch_dimensions_verified;

SELECT dp.id, dp.plan_number, ds.id AS stop_id
FROM delivery_plans dp JOIN delivery_stops ds ON ds.plan_id = dp.id
WHERE dp.status IN ('DRAFT','PLANNED','ASSIGNED')
  AND NOT EXISTS (SELECT 1 FROM fulfilments f JOIN fulfilment_items fi ON fi.fulfilment_id = f.id
                  WHERE f.sales_order_id = ds.sales_order_id AND f.status = 'POSTED');

ROLLBACK;
```

Before rollout, have the owner sign off the unresolved rows, available staff roles, affected warehouse and delivery holds and the rollback procedure. Record identities and disposition without posting repairs during diagnosis. Re-run the read-only checks and the representative authenticated browser workflow after approved configuration.


### V33 verification and artifacts

- Offline Docker Maven suite used PostgreSQL Testcontainers. Backend/target/phase30a-remediation-final.log records 37 passed, no skips or failures.
- python -B verification/phase30a/warehouse_api.py --delivery-browser and python -B verification/phase30a/receiving_browser.py both exited 0. Phase 3.0-A guarded Spring applied V33 to the retained disposable V32 fixtures. Chrome dispatch refusal capture is artifacts/phase30a-dispatch-capacity-refusal.png.
- From Frontend, npm.cmd run lint and npm.cmd run build -- --outDir ../artifacts/phase30a-remediation-frontend both exited 0. The read-only queries above ran successfully against the guarded V33 copy.

## Final acceptance handover

Operational Cairo is active with DistribuMind Warehouse as primary, DistribuMind Purchase as Purchasing member, and Development Warehouse as receiving member. These were owner UI changes and were verified in persisted records. Giza and Dev Test stay on hold. Keep new dispatch unavailable until real vehicle ratings, verified product dimensions and eligible coordinator and driver assignments exist.

The final Cairo procurement and partial receipt were carried out on a current PostgreSQL 16.16 clone of the configured database. On the clone, three accepted units produced three on hand, one +3 ledger row and seven remaining units. Role, peer, independent approval, replay and excess checks passed. The live V33 application remained available. All 53 operational fingerprints matched before and after testing. The scoped evidence is in the test matrix and final execution report.
