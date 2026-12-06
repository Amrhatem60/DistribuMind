# DistribuMind Frontend

React and Vite frontend for the DistribuMind ERP project.

## Run locally

1. Install Node.js LTS.
2. Run `npm install` in this directory.
3. Set `VITE_API_BASE_URL` in `.env` to the Spring API origin, for example `http://localhost:8080`.
4. Run `npm run dev` and open the URL printed by Vite.
5. Run `npm run lint`, `npm test` and `npm run build` before verifying workflow changes against Spring.

Business requests use Spring `/api/v1` routes. Authentication requests use `/auth`. Login, refresh, logout, current-user lookup, and protected routes use Spring JWT endpoints. The current browser session stores tokens in `sessionStorage`; this is script-readable and requires production security review.

## Current integration

The dashboard, master data, purchasing, receipts, inventory, pricing, demand plan, users, roles, audit, and notifications use Spring APIs. Purchasing supports draft management and approval. Receipts distinguish physical and accepted quantities. Inventory includes the stock ledger, adjustments, and staged transfers. Price lists support quantity tiers and a quote lookup. Customer credit status shows issued receivables and confirmed commitments.

Demand planning displays the issue-out proxy and actual invoiced units separately. The dashboard uses issued invoices and completed delivery records. What-If stores baseline and results in Spring before requesting an explanation. AI explanations describe the values supplied by Spring.

## Security and limitations

- Frontend route guards improve navigation only; Spring enforces authorization and record scope.
- Do not put Anthropic credentials in this app. The browser calls Spring only.
- There are no demo credentials or frontend business-data mock stores.
- Some of the 22 module routes remain UI placeholders while backend workflows and unresolved business decisions are completed.

See the root `DISTRIBUMIND_IMPLEMENTATION_PROGRESS.md` and `DISTRIBUMIND_REQUIRED_DECISIONS.md` for verified status and open policy decisions.
