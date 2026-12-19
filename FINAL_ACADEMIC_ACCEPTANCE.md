# DistribuMind final academic acceptance

**GO for the 15 December academic presentation with the verified workflow and existing recordings.** Present the historical dataset as synthetic reporting data. Use the disposable restored transaction as evidence of the complete operational workflow. The persistent demo is running with the corrected release build.

## Fulfilment and transaction evidence

The reported HTTP 409 came from the legacy direct fulfilment endpoint. It intentionally rejects new stock issues. The supported delivery-plan **Dispatch** action verifies vehicle capacity and calls the shipment fulfilment service to post the stock issue. The application guidance now makes that sequence explicit. The safety guard and posting code are preserved.

The restored-copy acceptance posted PO `PO-20261214034409154` and a 20-unit receipt after independent approval, then confirmed an 80-unit order and dispatched 50 packed units. The stock issue had one inventory operation and one `SALES_FULFILMENT_POSTED` audit event. Replaying dispatch posted nothing additional.

| Stage | Physical units | Reserved units | Available units | Carrying value |
|---|---:|---:|---:|---:|
| Before receipt | 100 | 0 | 100 | EGP 1,200 |
| After receipt | 120 | 0 | 120 | EGP 1,440 |
| Confirmed and packed | 120 | 80 | 40 | EGP 1,440 |
| Dispatched and delivered | 70 | 30 | 40 | EGP 840 |
| After accepted three-unit return | 73 | 30 | 43 | EGP 876 |

Finance was blocked before proof. After the assigned driver recorded proof, Finance issued `INV-2026-000001` for EGP 1,000 and allocated EGP 1,000 of a recorded EGP 1,200 receipt, leaving zero outstanding and EGP 200 unapplied. Duplicate billing was rejected. The return produced EGP 60 in available customer credit. A separate representative transfer closed with ten units received, EGP 120 carrying value and zero remaining custody. [Transaction assertions](artifacts/academic-priority/final-release-verify-d4644fe72e/final-results.json) · [Dispatch](artifacts/academic-priority/final-release-verify-d4644fe72e/dispatch-stock-issue.png) · [A4 PDF](artifacts/academic-priority/final-release-verify-d4644fe72e/INV-2026-000001.pdf) · [Payment](artifacts/academic-priority/final-release-verify-d4644fe72e/payment.png) · [Closed transfer](artifacts/academic-priority/final-release-verify-d4644fe72e/closed-transfer.png)

## Financial and fixture reconciliation

- The persistent dataset contains 60 orders, 48 invoices, 48 payments, 36 delivery plans and 153 recorded stock movements. All ten legacy posted transfers have paired movements with zero net quantity and carrying value. The order population includes ten confirmed, six draft, nine partially fulfilled and 35 invoiced orders.
- Historical issued invoice headers total **EGP 140,100**. Recorded receipts of **EGP 50,921** consist of **EGP 30,011** allocated and **EGP 20,910** unapplied. Current outstanding receivables are **EGP 109,723**, and known inventory carrying value is **EGP 1,841,985.75**.
- The additive credit repair registered ten legacy notes in the managed ledger and posted seven capped settlements. Of **EGP 529** approved, **EGP 366** remains applied to receivables. **EGP 163** remains recoverable on the three fully paid invoices' customer accounts as EGP 47, EGP 52 and EGP 64. The repair preserved issued snapshots and outstanding totals. It was executed once on the persistent demo after the successful restore rehearsal.
- From 1–14 December at company scope, Dashboard and BI billed sales agree at **EGP 25,922** in issued headers. BI and the English Assistant agree at **EGP 25,631** net after **EGP 291** in approved credits. Profitability uses **EGP 22,140** of recorded invoice lines, **EGP 7,302** of recorded line COGS, and **EGP 14,838** of line contribution at **67.02%**. The EGP 3,782 header-to-line difference comprises +406, +715, −10, +1,105, +1,576 and −10 on `DM-INV-0014`, `0017`, `0018`, `0020`, `0023` and `0024`, respectively. All December lines in this report have recorded costs. The Profitability page identifies the line-only denominator and BI withholds company-wide contribution while the header residual lacks cost evidence.
- Historical invoice headers, lines and immutable snapshots were preserved. Twelve historical allocations are dated before their linked invoice, 32 historical invoices lack timely proof in stored history, and two historical return items lack an original fulfilment-line link. These are limitations of the synthetic fixtures. The acceptance transaction demonstrated the current guards directly. [Read-only reconciliation](artifacts/academic-priority/final-build-8e61cbed/persistent-reconciliation.txt) · [Profitability](artifacts/academic-priority/final-release-verify-d4644fe72e/profitability.png) · [BI](artifacts/academic-priority/final-release-verify-d4644fe72e/bi.png) · [English Assistant](artifacts/academic-priority/final-release-verify-d4644fe72e/assistant.png)

## Security, tests and persistent demo

- Verified persistent Manager Mock OTP browser login and December Dashboard, Super Admin oversight, Finance invoice access, ordinary Admin denial, anonymous rejection and other-warehouse denial. Spring CORS rejected a foreign origin and the Mock OTP guard rejected forwarded requests. The additional persistent opt-in requires the Phase E preview profile, IPv4 loopback bind, exact demo ports, database identity, PostgreSQL major version and PGDATA path. Phase E registration and administrator activation and BI role-revocation evidence are carried forward from the accepted checkpoints.
- Passed 35 backend tests, three focused Mock OTP tests, 21 frontend tests, ESLint and both production builds. Chrome verified the restored-copy transaction, Dashboard, BI, Profitability, English Mock Assistant, What-If and all five OR models. The default transportation run remained EGP 3,100 versus EGP 6,000 and default EOQ remained 1,000 units at EGP 2,000 annually. Financial Intelligence calculator evidence comes from the accepted BI checkpoint and the completed TVM recording scenes. The separate accepted formulation run supplies mobile and live-edit evidence.
- The verified backup is `academic_demo_20261214T013336Z.backup`. PostgreSQL successfully restored it into the disposable cluster. SHA-256 is `255a1c5ce2e5b16343534ad3d20cee6156ee8e3f42a42d6e9a5459d9d0d0f0d5`. Seed, enrichment and credit scripts replayed safely on the restored copy. Persistent restart verified listener ownership, selected `final-build-8e61cbed`, and preserved the stock and invoice-document fingerprints plus order, payment and movement counts. The migration history remains V1–V39 and V44–V46.
- The launcher honors explicit real-provider configuration and passes the same internal token to Java and Python. A controlled configuration check verified explicit real mode and rejection of placeholders. The running demo uses Mock AI. Live Anthropic connectivity remains unverified. [Persistent restart log](artifacts/academic-priority/final-build-8e61cbed/persistent-restart.log) · [Permissions evidence](artifacts/academic-priority/final-build-8e61cbed/persistent-browser/permissions.json) · [Dashboard](artifacts/academic-priority/final-build-8e61cbed/persistent-browser/manager-dashboard-1080p.png) · [Phase E](docs/PHASE_3_0_E_CHECKPOINT.md) · [BI authorization](docs/BI_FINANCIAL_INTELLIGENCE_CHECKPOINT.md) · [OR formulation](docs/OR_MATHEMATICAL_FORMULATION_CHECKPOINT.md)

From Windows CMD in the priority worktree, use `call START_DEMO.cmd` and open http://127.0.0.1:15892/login. Use `call STOP_DEMO.cmd` for the owned demo processes. See the [account and workflow guide](DEMO_GUIDE.md).

## Completed recordings

The video report confirms 1920×1080 H.264 MP4, complete decoding, and **8/8** scenes in the **76.433-second** short recording and **20/20** in the **369.433-second** full recording. Both recordings are preserved. The reconciled figures did not change. Describe EGP 14,838 as invoice-line contribution, and EGP 163 as available customer credit. The recordings use edited OR inputs, including EGP 3,400 transportation versus EGP 6,000 and roughly 1,095 EOQ units. The default fixtures retain the separately verified results above. [Production report](artifacts/academic-demo/video/VIDEO_PRODUCTION_REPORT.md) · [Short V2](artifacts/academic-demo/video/output/DistribuMind_Short_Demo_V2.mp4) · [Full demo](artifacts/academic-demo/video/output/DistribuMind_Full_Demo.mp4)

## Changed files

| Area | Files and reason |
|---|---|
| Backend | `ProfitabilityService.java` for header versus line coverage, `MockOtpMode.java` for explicit persistent opt-in and forwarded-header rejection, and `MockOtpModeTest.java` for guard coverage. |
| Frontend | `ProfitabilityPage.jsx` for explicit line contribution and margin, and `SalesOrdersPage.jsx` and `DeliveryPlansPage.jsx` for supported dispatch guidance. |
| Runtime | `demo_runtime.py` and `START_DEMO.cmd` for artifact selection, listener ownership, persistent markers and AI mode handling. |
| Fixtures and verification | `persistent_demo_seed.sql` and `persistent_demo_enrichment_v1.sql` for atomic idempotency. `reconcile_demo_customer_credits.sql`, `final_demo_reconciliation.sql`, `final_release.py`, `persistent_release_smoke.py`, `or_workspace.py`, `source_inventory.py`, and `verification/phase30c/acceptance.py` for guarded correction, reconciliation and reproducible acceptance. |
| Handover | `DEMO_GUIDE.md`, `ACADEMIC_TECHNICAL_INVENTORY.md` and this acceptance report. |
