# DistribuMind Phase 2 testing report

## Automated checks

| Component | Result |
| --- | --- |
| Frontend | ESLint passed, all 3 Node tests passed, and the Vite production build succeeded. Recharts is built as a separate lazy-loaded chunk. |
| Spring Boot | Maven `package` succeeded with 30 tests, 0 failures, 0 errors and 0 skipped. The build used an isolated Maven output directory and disposable PostgreSQL containers. |
| Database | A fresh disposable PostgreSQL database applied Flyway V1–V24 and passed Hibernate schema validation. The existing migration regression also ran. |
| Analytics and assistant persistence | PostgreSQL tests cover issued sales by date, conversation persistence and ownership, demand context, and a Manager's access to their own saved scenario metrics. Existing procurement, stock, finance, delivery and returns regressions ran. |
| FastAPI | 40 pytest tests passed, with two upstream deprecation warnings. New tests cover internal authentication, structured request validation, explicit simulated responses, missing-provider-key behavior and no-context replies. |

## Verified in Chrome

- Welcome on desktop and a 390 px viewport. Protected navigation redirected to login.
- Registration created a real SALES_REP session. Confirm-password mismatch was blocked before submission, and a duplicate-email API request was rejected. Login, logout and the role-specific landing page were exercised.
- Spring returned HTTP 403 for a signed-in Sales Rep calling the assistant endpoint. Another manager received HTTP 404 for reads, writes and deletion against the first manager's conversation.
- The dashboard displayed current database aggregates and an empty-period state. The assistant showed the mock indicator and backend metric cards. Chrome exercised the first-message title, rename, history reload, deletion, and a 390 px viewport.
- With a dated invoice in the disposable database, the dashboard rendered a revenue chart and exposed its EGP 2,450 value in the data table. Changing the date range excluded the invoice from the chart.
- All 22 sidebar module routes opened under an account with Admin and Manager roles. Chrome created a category and confirmed it remained after reload. Delivery detail displayed the stored stop address and the fixture's 100 kg load against the assigned vehicle's 1,000 kg capacity. The account menu, desktop sidebar collapse and mobile navigation were exercised.
- Stopping the disposable FastAPI process produced an assistant error with a retry action. Reopening the conversation confirmed the unanswered question was saved.
- A final manager smoke test displayed the saved scenario's baseline and assumption-based result through Spring and mock FastAPI, then displayed the two demand signals in a new chat. A second manager asking the same scenario question received no private metric cards.

Chrome ran against a disposable PostgreSQL database and local Spring, FastAPI and Vite processes. The project’s existing PostgreSQL container and ERP records were left untouched.

## Remaining verification

- Claude was not called because a valid authorized key was unavailable.
- Browser checks used Chromium. Cross-browser layout, screen-reader acceptance and exhaustive coverage of every role and workflow remain open.
- The delivery visualization uses saved stop order and address snapshots. There are no geographic claims to verify in this phase.
