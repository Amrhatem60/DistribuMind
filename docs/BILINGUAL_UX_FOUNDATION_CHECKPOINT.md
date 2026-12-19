# Bilingual UX Foundation — Stage 1

Status: PASS — isolated Stage 1 foundation acceptance. Frontend, financial, password-login, Mock OTP and working preview-command checks passed. Advanced Decision Intelligence Phases 1, 2 and 3 passed their respective isolated gates. Existing Java (57), Python (26), and frontend (30) results are retained in the Phase 3 checkpoint.

Implemented centralized English / Egyptian Arabic locale context, persistence, direction, formatting, bundled Inter and Cairo (OFL), shared shell/authentication/notifications and generic workspace controls. No backend, migration or operational data changes intended. Font sources: https://github.com/google/fonts/tree/main/ofl/inter and https://github.com/google/fonts/tree/main/ofl/cairo.

Preflight: 14,527 MiB available RAM, 12,191 MiB commit, 8,645 MiB C: free and 233,326 MiB D: free. Existing processes left untouched. Java verification services used a 512 MiB maximum heap, two active processors and serial GC. Chrome used one instance with two renderer processes. All stages sequential. Protected demo and operational databases were never accessed. The restored archive identity and migration versions were verified before use.

## Verified gates

- Fresh frontend tests: 33 passed, 0 failed, including 3 new locale tests; lint passed; production builds passed for password and Mock OTP preview origins. Existing large-chunk warning retained.
- Accepted Phase 3 backend JAR reused byte-for-byte, SHA-256 `881AE039C80D1FB13C9A87DB8E4C23709CA9F882960787A3B32EC023582F6F4D`. No Java or Python source changes. Prior 57 Java and 26 Python passes are retained evidence, not new Stage 1 test executions.
- Final password acceptance `artifacts/academic-priority/bilingual-v1-37384299e0`: actual login, locale switch, en/ar-EG document attributes, refresh persistence, desktop sidebar mirroring, 390 px mobile width and sidebar, mixed identifier rendering, 45 route checks across nine roles, Purchasing specialist denial, unsent notification draft preserved, ERP data fingerprint unchanged. Two previous runner failures were corrected: Chrome DOM object serialization and CSS selector/scrollbar assumptions. Final runner exited 0.
- Fresh read-only invoice reconciliation and actual profitability API reproduce all owner-provided values. DM-INV-0013 applied credit EGP 43 explains the outstanding EGP 278. Three December invoices have future due dates with stored OVERDUE status. No historical changes. The exact colloquial Assistant question reproduced an ungrounded local response. See [audit](UX_BUSINESS_USABILITY_AUDIT.md).
- Separate Mock OTP run `artifacts/academic-priority/bilingual-otp-9b5abf2f00` exited 0. The existing guarded Phase E profile on 15889/18889/55489 issued a mock challenge, accepted Arabic-Indic digit entry through the canonical four-digit input, authenticated Manager, retained RTL and rendered the Arabic product list. ERP fingerprint unchanged. `mock-otp-ar-desktop.png` captures the initial form before challenge issuance.
- The documented `--fresh --preview` command started an owner-review preview in `artifacts/academic-priority/bilingual-v1-0d4805225d`. Both generated Manager and Purchasing credential files authenticated, HTTP preview returned 200, and Dashboard, BI and Profitability API reports passed for the same December period. Authenticated Product Details and existing invoice PDF preview were opened in Chrome; PDF download link generated. `audit-product-details.png`, `audit-invoice-pdf.png` and the three `*-reconciliation.json` reports retained. The owner-review preview is running with the resource monitor; temporary verification browsers and disposable acceptance services were shut down.

## Stage 1 changed files

`Frontend/src/i18n/{messages.js,locale.js,LocaleProvider.jsx,locale.css}`, `Frontend/src/assets/fonts/{Cairo.ttf,Cairo-OFL.txt,Inter.ttf,Inter-OFL.txt}`, `Frontend/src/main.jsx`, `Frontend/src/app/{App.jsx,Shell.jsx}`, `Frontend/src/features/auth/{PublicPages.jsx,Passwordless.jsx,passwordless.css}`, `Frontend/src/features/notifications/{NotificationsPage.jsx,notifications.css}`, `Frontend/src/components/WorkspacePrimitives.jsx`, `Frontend/src/features/modules/{ModulePage.jsx,stockHealth.css}`, `Frontend/src/features/optimization/optimization.css`, `Frontend/src/{styles.css,workspace.css}`, `Frontend/test/locale.test.js`, `verification/academic_priority/bilingual_foundation_acceptance.py`, and the four bilingual foundation documentation files, academic roadmap and priority handover. Build and run artifacts kept under `artifacts/academic-priority`.

## Browser evidence

All from the final password verification run `artifacts/academic-priority/bilingual-v1-37384299e0`: `products-en-desktop.png`, `products-ar-desktop.png`, `products-en-mobile.png`, `products-ar-mobile.png`, `login-ar-desktop.png`, `notification-ar-desktop.png`, `route-audit.json`, `profitability.json`, `finance-readonly.txt`, `assistant-egyptian.json`, `resource-monitor.log`.

## Preview (Windows CMD)

```bat
cd /d D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority
python verification\academic_priority\bilingual_foundation_acceptance.py --fresh --preview
```

URL `http://127.0.0.1:15903/login`, API 18903, database 55503, isolated local AI 18103. Current credential files: `artifacts/academic-priority/bilingual-v1-0d4805225d/preview-login.txt` and `purchase-preview-login.txt` in that same directory. Each restart restores a disposable archive and prints new credential file paths. The default preview uses password login, matching the previous Phase 3 configuration. Mock OTP uses the existing approved Phase E preview profile and ports, preserving all authentication policies. Stop the current preview before restarting it; use Ctrl+C in the launcher console. The optional isolated Mock OTP verification command is `python verification\academic_priority\bilingual_foundation_acceptance.py --fresh --otp`.

## Remaining scope

Shared locale and initial coverage only. Specialized screens (Dashboard, BI, Forecasting, Decision Intelligence, What-If, Assistant, Product Details, transaction-specific forms, profitability and invoices/PDF) remain partially English. Historic invoice line attribution and overdue display remain documented for the finance stage. Backend free-form errors and native browser validation may remain in English; full accessibility assessment and specialist chart localization are subsequent stages. No live AI, PDF redesign, new models, deployment or Phase D work. See [roadmap](BILINGUAL_UX_TRANSFORMATION_ROADMAP.md) and [glossary](BILINGUAL_BUSINESS_TERMINOLOGY_GLOSSARY.md).
