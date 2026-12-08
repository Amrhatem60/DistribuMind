# DistribuMind Frontend

React and Vite frontend for the DistribuMind ERP project.

## Run locally

1. Install Node.js LTS.
2. Run `npm ci` in this directory.
3. Set `VITE_API_BASE_URL` in `.env` to the Spring API origin, for example `http://localhost:8080`.
4. Run `npm run dev -- --port 5173 --strictPort` in Windows CMD and open `http://localhost:5173`.
5. Run `npm run lint`, `npm test` and `npm run build` before verifying workflow changes against Spring.

Business requests use Spring `/api/v1` routes. Authentication requests use `/auth`. Login, refresh, logout, current-user lookup, and protected routes use Spring JWT endpoints. The current browser session stores tokens in `sessionStorage`; this is script-readable and requires production security review.

Phase 2.1 retains the JWT contract. A future HttpOnly/Secure refresh cookie would reduce script access to refresh tokens and would require CSRF, origin and deployment review. A content-security policy and short token lifetimes remain complementary controls. The [local verification suite](../verification/phase21/README.md) uses separate accounts for each role.

## Current integration

The dashboard, master data, purchasing, receipts, inventory, pricing, demand plan, users, roles, audit, and notifications use Spring APIs. Purchasing supports draft management and approval. Receipts distinguish physical and accepted quantities. Inventory includes the stock ledger, adjustments, and staged transfers. Price lists support quantity tiers and a quote lookup. Customer credit status shows issued receivables and confirmed commitments.

Demand planning displays the issue-out proxy and actual invoiced units separately. The dashboard uses issued invoices and completed delivery records. What-If stores baseline and results in Spring before requesting an explanation. AI explanations describe the values supplied by Spring.

## Security and limitations

- Frontend route guards improve navigation only; Spring enforces authorization and record scope.
- Do not put Anthropic credentials in this app. The browser calls Spring only.
- There are no demo credentials or frontend business-data mock stores.
- The public welcome, login and registration sit outside the authenticated workspace. Dashboard charts use Spring aggregates. The assistant is available to ADMIN and MANAGER, and delivery uses a labeled schematic based on saved stop order.

See the root `DISTRIBUMIND_IMPLEMENTATION_PROGRESS.md` and `DISTRIBUMIND_REQUIRED_DECISIONS.md` for verified status and open policy decisions.
