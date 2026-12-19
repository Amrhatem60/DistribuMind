# Printable Sales Invoices checkpoint

The Phase 3.0-E entry gate passed in the priority worktree. The [Phase E checkpoint](PHASE_3_0_E_CHECKPOINT.md) records E1–E7 and the accepted isolated security, migration, API, browser and ERP regression runs.

## Implementation

- Finance captures a printable snapshot in the existing issue transaction. The document uses the persisted invoice quantities, prices, discounts and totals. It captures the billing identity, item labels and units, due date, payment terms and issuer identity and logo at issue. The displayed settlement status comes from Billing when the document opens.
- V46 adds an append-only snapshot and backfills already-issued invoices from their original invoice amounts. Historical names, descriptions, payment terms and issuer branding are shown as unavailable when they were never captured. Legacy totals remain authoritative even if historical line amounts cannot be reconciled.
- The document endpoint uses the same Billing access rule as invoice details. The browser makes one A4 PDF for the embedded preview, download and the PDF viewer's print action. Item headings repeat across pages. No invoice fields are recalculated by the client. [pdfmake table and pagination documentation](https://pdfmake.github.io/docs/0.1/document-definition-object/tables/)
- The Corporate Premium layout uses navy `#142B49`, steel blue `#315D87` and white paper. The document uses issuer branding rather than the ERP mark. The worktree contains no approved issuer logo. Deployments can configure `INVOICE_ISSUER_NAME`, `INVOICE_ISSUER_ADDRESS` and `INVOICE_ISSUER_LOGO_PATH` for approved PNG or JPEG artwork. Isolated preview fixture branding is explicitly synthetic. The template is in English and embeds Amiri for Arabic fields. [Amiri font source and license](https://github.com/google/fonts/tree/main/ofl/amiri)
- The layout is a candidate for final owner visual approval. The academic Billing model provides no tax amount or tax rate to print.

## Verification on 13 December 2026

The populated V45→V46 run preserved 77 table fingerprints. Chrome issued an invoice after delivered-shipment proof, followed the payment and return-credit workflow, and verified printable access, unchanged issued data after master-data edits, real downloads and the PDF viewer print handoff. PDF inspection verified Arabic text, EGP values and A4 dimensions, including a four-page historical invoice with repeated headings. The fresh V46 run verified the six-page demonstration invoice used by preview and all 65 lines. Both runs used the priority worktree ports, which were released after verification.

- 21 backend unit tests, 55 ERP PostgreSQL regression tests and 12 frontend tests passed. Maven packaging, ESLint and the Vite production build passed. The PDF engine and fonts load when the preview needs them.
- Build `artifacts/academic-priority/invoice-build-4f5a096d`. Populated upgrade, browser screenshots and PDFs `artifacts/academic-priority/invoice-verify-08e8c3bad6`. Fresh install and demo PDF `artifacts/academic-priority/invoice-verify-296d65f79d`.
- V1–V39 and V44–V45 matched the accepted packages byte for byte. V40–V43 remain reserved. The operational database and original Phase D checkout stayed outside verification. Any later integration above an applied V46 follows the forward-only strategy documented in the Phase E checkpoint.
- The candidate awaits final owner visual approval. BI and Financial Intelligence is the next academic priority.

## Windows CMD preview

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\invoice_acceptance.py --preview --fresh
```

Open `http://127.0.0.1:15889/login` and sign in as `or-finance@example.test` using the displayed development code. Go to **Invoices → DEMO-INVOICE-001 → View → Preview printable invoice**. Choose **Download PDF** or **Open PDF to print**. Use actual size and A4 in the PDF viewer. Stop the isolated preview with Ctrl+C. The launcher reads `artifacts/academic-priority/invoice-build.txt` for the verified package and frontend build.
