# Bilingual UX transformation roadmap

Stage 1 established the locale contract, shared UI foundation and audited backlog and received owner visual approval. Stage 2 Corporate UI & Design System Transformation was separately authorized. Phase 1–3 decision intelligence remains accepted and preserved.

19 December 2026 owner-authorized release freeze: essential Stage 3 operations, invoice correction and bilingual PDF, grounded Egyptian Arabic Assistant stock intent and focused decision usability passed the compact priority release gate. Full Stage 3/4 transformation remains deferred. Academic presentation recommendation GO. [Priority release checkpoint](PRIORITY_RELEASE_COMPLETION_CHECKPOINT.md).

| Stage | Proposed scope | Acceptance focus |
|---|---|---|
| 1 | Shared bilingual foundation and usability audit | en/ar-EG, RTL, persistence, role access, locale formats, desktop/mobile and audit evidence |
| 2 | Corporate UI & Design System Transformation — isolated PASS | Shared visual tokens, shell, forms, tables, dialogs, analytical presentation, bilingual responsive and keyboard behavior; preserve workflows. [Checkpoint](CORPORATE_UI_DESIGN_SYSTEM_CHECKPOINT.md). Await visual approval. |
| 3 | Decision-oriented forecasting and optimization | Stock and demand first, ERP-derived defaults, advisory recommendations, progressive disclosure, risk color semantics and conditional probabilities |
| 4 | BI, finance and printable documents | Comparable period/scope/metric, reconciliation drill-down, credit detail, due-date semantics, bilingual immutable A4 invoice presentation |
| 5 | Assistant UX and Egyptian Arabic | Local intent recognition, authorized data, grounded recommendations, locale-aware answer presentation, graceful service fallback |

Each later stage requires owner authorization. No Phase D or advanced routing work is included. Financial history and existing transaction approval rules are protected throughout.

## Architecture contract

Use `useI18n(namespace)` for application-owned text, scoped dictionaries, plural rules, and localized display formatting. English is the source fallback. Persist locale in browser storage and set document language and direction. Keep domain identifiers and free-form business records verbatim, isolate mixed-direction content with `bdi` or `dir=auto`, and keep canonical form/API values. Use Cairo business dates and EGP for monetary display. Locale must never affect calculations, authorization or persisted data. Use logical layout properties and verify both directions in Chrome. Bundle fonts locally with their licenses.

AI requests should carry locale as presentation context, preserving original question and authorized structured data. Normalize Egyptian Arabic only for intent matching and retain original text. Route ordinary stockout questions to scoped inventory alerts, ask for missing assumptions only in risk modeling, and render alerts with authorized stock quantities, warehouse labels and review actions. Exercise Arabic variants and English parity against the same facts without requiring a provider.

Invoice rendering should take locale as a presentation input to the immutable document snapshot. Translate labels, preserve company/customer identity and totals, mirror table layout, isolate identifiers and validate Arabic glyph shaping, bidi order, text extraction, multi-page headers and print/PDF parity. Keep A4, approved branding and authoritative financial totals. No statutory compliance claim.
