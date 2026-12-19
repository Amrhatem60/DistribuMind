# Phase 3.0-E implementation checkpoint

The priority worktree is based on Phase C at `acb2c4c`. The verified Limited OR Foundation is present. Phase D and the operational database are outside this worktree's verification scope. The approved E1–E7 scope is recorded in the academic release roadmap.

The interrupted session left the V44–V45 migration candidates, Super Admin and OTP services, session revocation, notification services, dashboard filters and the passwordless form. Its build directory contained no test reports or packaged JAR. The resumed backend compile exposed a missing purchase-order controller import. The import was restored and the first consolidated run passed 17 targeted backend tests and Maven packaging.

The resumed frontend connects the administration and notification routes, unread bell and notification center, clickable KPI links, warehouse stock health, product descriptions and purchase-order detail sections. The populated V39 upgrade, browser/API checks and 55 ERP PostgreSQL tests passed in `artifacts/academic-priority/phase-e-verify-8e06c4be8d`. The final build `phase-e-build-d4a97356` passed fresh install, browser/API acceptance and all 55 ERP PostgreSQL regressions in `artifacts/academic-priority/phase-e-verify-648b2ab1aa`.

| Requirement | Isolated acceptance |
| --- | --- |
| E1 | Super Admin provisioning, account administration, denied ordinary Admin grants and denied privileged-account changes. Phase B self-approval and role-gated Finance reads stayed enforced. |
| E2 | Email and phone sign-in, registration and pending activation, resend, expiry, attempt limits, replay, legacy sign-in and revoked access/refresh sessions. Browser checks covered registration and phone sign-in. |
| E3 | Individual, role, warehouse and all-active targeting, audience deduplication, stale-preview and duplicate-send denial, history, read controls, unread count and automatic low/out-of-stock alerts. |
| E4 | Product description and warehouse detail, scoped physical, reserved and available stock, unknown balances and stock status. |
| E5 | Chrome followed all four KPI links with the corresponding server-side filters. |
| E6 | Chrome opened the purchase-order detail and verified supplier, ordered, outstanding, subtotal and receiving details. |
| E7 | 21 backend unit tests, 55 PostgreSQL ERP tests, 9 frontend tests, ESLint, both production builds and desktop/mobile Chrome acceptance. The original published migration files matched, the populated V39 upgrade preserved the original columns and checksums across 75 tables, and the OR transportation demo still solved at EGP 3,100. |

The reserved verification ports were released. The original Phase D worktree remains on its original branch at `acb2c4c`. The operational database stayed outside every verification target. Printable Sales Invoices are next under their separate approval.

## Security and operations

- Super Admin grants and privileged account changes require Super Admin authority. Ordinary administrators manage ordinary users and assign business roles. Business mutations continue to use their explicit operational roles, warehouse scope and separation of duties.
- Initial provisioning reads `PHASE_E_BOOTSTRAP_EMAIL` and `PHASE_E_BOOTSTRAP_SECRET` at startup when the database has never provisioned a Super Admin. The email must be new and the secret is hashed. Existing accounts keep their existing credentials outside the preview. Recovery through a second Super Admin retains the privileged account boundary. Recovery after permanent loss of all Super Admin access requires a separately authorized operator procedure.
- Mock OTP requires the isolated preview profile, loopback listener and inspected disposable PostgreSQL 16 cluster. Registration creates an inactive account with zero roles and an administrator must assign roles before activation. Four-digit codes demonstrate the flow only. Real out-of-band authenticators require a separate delivery and assurance design. [NIST SP 800-63B-4](https://pages.nist.gov/800-63-4/sp800-63b.html)
- Profile and role changes can revoke current sessions. Access tokens are checked against the active refresh-session record. Previously issued access tokens require refresh or sign-in after deployment.
- V44 adds the role and pending activation flag. V45 adds dispatch history, delivery metadata, transition-based stock alerts and a read-only stock health projection. Both preserve published V1–V39. V40–V43 are reserved.
- The stock view shows recorded sellable physical, reserved and available quantities. Unknown balances remain blank. Transfer and rejected custody quantities continue to use their existing workflows. Stock alerts use confirmed low, empty and fully reserved balances at operational warehouses and go to currently assigned warehouse operators. The recipient preview handles up to 1,000 active recipients per dispatch and the delivery screen displays the latest 100 dispatches.

## Preview and verification

From Windows CMD, use the existing isolated build artifacts.

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\phase_e.py --preview
```

The preview command runs in the foreground. Click the printed address or run `start "" http://127.0.0.1:15889/login` from a second CMD window. Ctrl+C shuts down the isolated services. A new preview uses a fresh synthetic database.

| Demo identity | Workflow |
| --- | --- |
| `phase-e-super@example.test` | Users, role grants and audit |
| `phase-e-admin@example.test` | Pending activation and notification management |
| `or-manager@example.test` | Dashboard filters, catalog, stock, purchase orders and OR |
| `or-warehouse@example.test` | Assigned warehouse stock and automatic stock notifications |

Use the development code displayed by the sign-in screen. Enter international phone numbers starting with `+`. Existing accounts keep their IDs and can sign in by existing email. Historical phone values lacking a country code require confirmed normalization outside the preview.

The build pointer is `artifacts/academic-priority/phase-e-build.txt`. The launcher uses only loopback and creates a PostgreSQL 16 cluster under the priority database artifacts. Run `python -B verification/academic_priority/phase_e.py --fresh` for fresh install acceptance. Omit `--fresh` for the synthetic populated V39 upgrade and add `--regression` for ERP PostgreSQL tests on the same isolated cluster. The upgrade uses the verified OR V39 build. The packaged frontend expects the backend at `http://127.0.0.1:18889`.

## Later migration integration

V44 and V45 can follow V39 in the priority line with the reserved gap. Before a combined first deployment, verify published V1–V39 and test the finalized Phase D migrations followed by Phase E migrations from a fresh or restored V39 database. If a deployment already has V44–V45, preserve those checksums and adopt the finalized unpublished D changes as forward migrations above that deployment's highest applied version. Reconcile the changes and rerun upgrade, fresh install and business acceptance before any release. The future combined test depends on finalized Phase D migrations.
