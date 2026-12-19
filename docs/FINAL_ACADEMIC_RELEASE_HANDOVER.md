# DistribuMind — Final academic release handover

19 December 2026. **Academic GO — accepted priority release, feature freeze. Mock OTP — ENABLED AND VERIFIED.** The exact accepted backend package is reused byte-for-byte (SHA-256 `EEAAE48C2AA185CB9BA769303E08CD4678D2115A62A8B191F4222731A551EDEC`). The frontend was rebuilt from the accepted source for the existing guarded OTP origin. No business logic, migration, authentication policy or production configuration changes. Worktree `DistribuMind-Priority`, branch `feature/academic-priority-features`.

## Presentation runtime

**Open http://127.0.0.1:15889/login.** The isolated Mock OTP presentation preview is running. API 18889, disposable PostgreSQL 55489, local simulated AI/forecast service 18106. Accounts are in `artifacts/academic-priority/academic-presentation-otp-b6cbbacd9b/otp-accounts.txt` (Manager and Purchasing identifiers; no password required). Enter the account email, select Get sign-in code, and enter the four-digit Mock OTP displayed directly on the screen. Arabic and English buttons switch locale without logout. Arabic-Indic digits are accepted. Sign out from the account menu to switch roles. The code is issued separately for each challenge; there is no real email or SMS delivery. Registration continues to require the established activation and authorization process. No code or token was retained in the verification report.

When the current preview is stopped, run from Windows CMD:

```cmd
cd /d D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority
python -B verification\academic_priority\academic_presentation_otp.py --fresh --preview
```

Wait for the printed URL and new `otp-accounts.txt` path. Ctrl+C in that launcher console stops its own temporary services gracefully. Each restart restores a fresh disposable synthetic dataset from the verified academic archive; changes are local to that run. If startup reports a busy port, check whether the existing presentation is already serving and stop only its own launcher before retrying. Check Java 17, Python, Node, PostgreSQL 16 binaries under `artifacts/academic-priority/dependencies/pg16/pgsql/bin`, the accepted build pointer and the run's backend/AI/frontend logs. Resource guard stops unsafe workloads; do not change system memory settings. Keep the existing 15905 password preview and earlier previews separate.

The persistent `START_DEMO.cmd`/`STOP_DEMO.cmd` infrastructure remains intact and configured for its existing guarded Mock OTP profile at 15892. Its runtime pointer still selects `final-build-8e61cbed`, whose backend hash differs from the accepted release; `demo_runtime.py` restricts the pointer to that established `final-build-*` artifact layout and startup may run initialization/migrations. Latest persistent runtime compatibility is therefore unverified. No persistent database startup, reseed, migration, pointer change or overwrite was performed. Use 15889 for the presentation of the latest release. See [DEMO_GUIDE](../DEMO_GUIDE.md) for the older persistent environment.

## Acceptance and academic evidence

| Verification | Actual result |
|---|---|
| Final priority release | 35/35 frontend, 26/26 focused Java, lint, production build, 45 authenticated routes across nine roles, exact finance/forecast/risk/Assistant checks, PDF and ERP fingerprint passed |
| Python | Previously accepted 26/26 on unchanged source; local service and forecasting API exercised in final release |
| Final OTP packaging | Accepted JAR hash matched; frontend build and guarded runtime startup passed. English Manager and Arabic Purchasing actual Chrome OTP login, Arabic digit entry, role denial, logout and registration entry passed. Forwarded OTP mode request rejected; ordinary password preview `/auth/otp/mode` false. Prior registration/activation policy acceptance retained. |

Evidence: [priority release checkpoint](PRIORITY_RELEASE_COMPLETION_CHECKPOINT.md), [OTP smoke result](../artifacts/academic-priority/academic-presentation-otp-67ecf0a3bf/otp-smoke-result.txt), [English login](../artifacts/academic-priority/academic-presentation-otp-67ecf0a3bf/otp-login-en.png), [Arabic login](../artifacts/academic-priority/academic-presentation-otp-67ecf0a3bf/otp-login-ar.png). [Academic evidence pack](academic-release/ACADEMIC_EVIDENCE_PACK.md) contains refreshed measured source statistics, technology stack, OOP/SOLID and design references, architecture, database and API boundaries, models, security and current acceptance. Historical test totals overlap; keep them separate.

## Presentation update brief

No editable PowerPoint presentation was found in the priority worktree. Keep the owner's existing slide structure and replace the matching outdated statements below, derived from the historical academic evidence pack. Exact slide numbers remain unverified. Do not add an ERD. Preserve separate Conclusion and Thank You slides.

| Outdated claim | Replacement fact |
|---|---|
| Forecasting deferred / under development | Six eligible models in V2: naive, moving average, exponential smoothing, ridge trend, seasonal naive, Croston SBA. Rolling evaluation, confidence and stock/replenishment outlook. |
| Only five OR models | Five original models plus constrained EOQ, supplier/lot allocation, period inventory and redistribution, LP/MILP capacity and mix, load/assignment/distribution, epsilon-constraint comparison, four risk capabilities. Ordinary users see business recommendations. |
| Stochastic optimization deferred | Seeded Monte Carlo, joint stress, robust minimax and two-stage stochastic procurement are verified. Reference 108 expected demand, 30% shortage probability, 12 unmet; robust order/cost 140, stochastic order 100/cost 136 EGP. |
| AI Assistant dependent on external AI | Deterministic authorized ERP facts and local response, optional provider narrative; Egyptian Arabic stock inquiry returns four out-of-stock and three low-stock balances in the verified fixture. Live Anthropic unverified. |
| English-only ERP/invoices | en/ar-EG switch, RTL, Inter/Cairo, locale formatting and bilingual A4 invoice PDF. Arabic text runs are image-based and financial amounts remain exact. |
| Outstanding fulfilment defect or incomplete priority acceptance | Latest isolated priority gate PASS, 35 frontend/26 Java and 45 role-route checks; dispatch and financial invariants preserved. Historical invoice attribution residual EGP 3,782 disclosed. |
| Authentication presentation unclear | Local Mock OTP ENABLED AND VERIFIED in English and Arabic; on-screen challenge, role controls, no real SMS/email. Production remains disabled. |

Use the evidence pack for model and architecture slides. Cite EGP 3,100 transportation optimum and EGP 2,900 savings only for the verified reference inputs. Use original invoice amount 642, allocated 321, credit 43, outstanding 278 EGP; recorded line contribution 14,838 EGP, not complete company profitability. The acceptance scope is academic and isolated.

## Video readiness and recording sequence

Existing deliverables preserved: [Short V2](../artifacts/academic-demo/video/output/DistribuMind_Short_Demo_V2.mp4), 76.433 seconds (8/8 scenes); [Full](../artifacts/academic-demo/video/output/DistribuMind_Full_Demo.mp4), 369.433 seconds (20/20 scenes). [Production report](../artifacts/academic-demo/video/VIDEO_PRODUCTION_REPORT.md) records full decode and exact metadata. Both are genuine earlier evidence; they predate the latest forecasts, advanced risk, bilingual UI/Arabic invoices and intent correction, and use the older recorded inputs. They remain usable with a short live supplement. Existing `artifacts/academic-demo/video/RE_RECORD.cmd` and `record_demo.mjs` target the older persistent 15892 runtime and previous scenes. Do not run them for the new preview or overwrite any MP4. No videos were regenerated.

Suggested manual recording from **15889** using the existing screen recorder. Sign in before recording sensitive account details; never display credentials or actual OTP in exported recordings beyond the clearly labeled mock workflow if needed. Use read-only views and prepared advisory scenarios.

| Time | Short sequence (115 seconds) |
|---|---|
| 0–10 | Mock OTP/local sign-in and bilingual switch |
| 10–25 | Manager dashboard and current KPI scope |
| 25–40 | Stock health, product detail and actionable warehouse review |
| 40–60 | Forecasting: available stock, expected issues, shortage, remaining and confidence |
| 60–78 | Decision Intelligence risk reference and explicit assumption |
| 78–95 | Arabic Assistant exact stock question and grounded results |
| 95–110 | Invoice DM-INV-0013 settlement and Arabic PDF |
| 110–115 | Conclusion |

| Time | Full sequence (approximately 420 seconds) |
|---|---|
| 0–30 | Local Mock OTP, EN/AR shell, Manager role |
| 30–90 | Products/suppliers/customers, purchasing history, PO draft and independent approval stages |
| 90–150 | Scoped warehouses, stock health, inventory movements and transfers |
| 150–210 | Sales/fulfilment/delivery records, invoice and credit reconciliation, bilingual PDF |
| 210–265 | Dashboard, BI period/scope, profitability and historical limitation |
| 265–325 | Forecasting with existing evaluated fixture and replenishment outlook |
| 325–375 | Original and advanced Decision Intelligence, robust/stochastic reference and What-If baseline |
| 375–410 | Egyptian Arabic Assistant, verified measures, stock-health drill-down; Purchasing role access if time |
| 410–420 | Conclusion and separate Thank You |

## Submission inventory and owner Git actions

- Include reviewed `Backend/src`, `Backend/pom.xml`, `Frontend/src`, `Frontend/package.json` and lockfile, `AI-Service/app` and requirements, verification scripts including the new OTP launcher, approved seed/fixture SQL, `.env.example` with placeholders, startup guidance, README and selected technical documentation. Current academic evidence pack and checkpoint are canonical.
- Submit the owner's updated presentation and selected genuine short/full MP4s, screenshots and invoice PDFs separately. Existing screenshot and video paths are in the priority checkpoint and video report. The ignored runtime build, release pointer, PostgreSQL binaries and verified synthetic archive are needed for the documented local launch; a clean clone alone does not include these. The launcher reads and validates `artifacts/academic-demo/backups/academic_demo_20261214T013336Z.backup` and restores only to a new guarded disposable cluster. Share an owner-reviewed synthetic archive/seed package only through the intended submission channel. Keep operational/real database backups private.
- Existing `.gitignore` covers `.env`/`.env.*` except examples, `node_modules`, virtual environments, `target`, `dist`, JARs/logs, backup files and `/artifacts/`. Filename audit found tracked `.env.example` files only among obvious env/backup/credential paths. Review examples for placeholders and review all new/untracked source before staging. Exclude runtime credentials, tokens, OTPs, PID/config files, raw operational/persistent backups, browser profiles, Maven/Node caches and generated dependencies; no secret values were printed. Select public evidence explicitly outside ignored runtime trees if needed.
- Branch is `feature/academic-priority-features`, uncommitted changes remain. No staging, commit, push, merge, reset, stash or branch change was made. Owner reviews inclusion/exclusion and authorizes any future Git operation. No distributable archive or new video was generated.

## Limitations

Historic December EGP 3,782 invoice header/line discrepancy, partial attribution and contribution limitations preserved. Arabic PDF text runs are visually shaped but partially nonselectable. Specialized localization, exhaustive accessibility, complete commercial security/compliance certification, live AI, Phase D, advanced routing and operational deployment remain deferred. No unresolved critical blocker for the verified isolated presentation. Freeze development at this release.

## BI suite localization update (19 December 2026)

Partial localization acceptance under the owner's usage-limited priority: all five module entry pages and representative business-critical results were localized and verified in both languages. Full coverage of all inner tabs, advanced model forms, server-derived messages and dynamic labels remains open. The latest verified presentation pointer selects `academic-bi-ar-build-final`; the accepted backend JAR is reused exactly. The existing academic archive was restored into a fresh disposable database, with the persistent demo untouched.

- Frontend lint, 36/36 tests and production build passed.
- Chrome desktop: BI (7 metric cells), profitability (4), forecast (7), What-If (2), transportation optimization (3) matched between English and Arabic. Transportation returned EGP 3,100 optimum, EGP 6,000 baseline and EGP 2,900 savings. RTL screenshots for both languages and test evidence are in `artifacts/academic-priority/academic-presentation-otp-b6cbbacd9b`.
- Arabic Manager Mock OTP (Arabic-Indic input) and English Purchasing Mock OTP passed. Purchasing was denied BI, profitability, What-If and Decision Intelligence; forecasting was permitted. Arabic denial passed. The first denial check used an incorrect expected wording; the corrected guard assertion passed separately.
- Remaining visible English includes forecast model names and units, some generated constraints and table headings, model-specific risk/resource/procurement details, validation messages and backend explanations. No exhaustive internal-dialog or mobile verification was performed. Full Arabic localization acceptance remains pending.
- The presentation URL and CMD launcher above remain valid. No change to business logic, authentication configuration, or persistent runtime.
