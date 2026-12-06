# DistribuMind – Frontend

React + Vite frontend starter for the Wholesale & Distribution ERP project.

## Run locally
1. Install Node.js (LTS).
2. Open this folder in VS Code.
3. Run `npm install`
4. Run `npm run dev`
5. Open the local URL printed by Vite.

## Demo login
The UI currently uses demo authentication:
- Email: `admin@distribumind.com`
- Password: `demo123`

## What's included
- Responsive application shell, sidebar navigation and top bar
- Login screen and protected app routes (demo-only client-side guard)
- Overview dashboard with KPI cards and Recharts charts
- Reusable data-table and create-record modal
- Master data, purchasing, inventory, sales, finance, distribution, returns,
  planning & intelligence, and administration screens
- API client placeholder with JWT token handling
- Mock data so the UI works before backend endpoints are ready

## Connect the backend
Set `VITE_API_BASE_URL` in `.env` to the Spring Boot API base URL.
Replace mock operations in `src/data/mockData.js` and `src/services/api.js`
with the actual endpoints from the team's OpenAPI/Swagger contract.

Important: frontend route guards are only for user experience. Enforce roles,
permissions, validation, and business rules on the backend. Never put the
Claude API key in the browser; the frontend should call the backend endpoint
and display the returned AI explanation.

## Main folders
- `src/app`: routing and app shell
- `src/components`: reusable UI
- `src/features`: feature screens
- `src/services`: API client and auth helpers
- `src/data`: demo data
