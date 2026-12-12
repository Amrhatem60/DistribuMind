# DistribuMind design system

The [Academic Release V1.0 roadmap](DISTRIBUMIND_ACADEMIC_RELEASE_ROADMAP.md) applies the existing Corporate Premium design to essential academic workflows. The approved personnel card, fleet control center, commercial document and advanced branding directions are retained for the [Commercial Release roadmap](DISTRIBUMIND_COMMERCIAL_READINESS_ROADMAP.md).

**Approved direction · Corporate Premium.** Applies to every responsive web section, including AI. This document records design requirements for future work.

| Token | Value |
|---|---|
| Primary | `#142B49` |
| Secondary | `#315D87` |
| Background | `#E8EEF5` |
| White | `#FFFFFF` |
| English typography | Inter |
| Arabic typography | Cairo |

Use shared navigation, forms, tables, spacing, icons, controls and states across modules. Support Arabic and English, including RTL layout, reading order and directional navigation. Use semantic status colors consistently and pair them with meaningful labels. No separate AI visual identity or unrelated section themes. Validate responsive reflow, contrast, keyboard operation and localized states through the [acceptance plan](DISTRIBUMIND_PHASE3_ACCEPTANCE_TEST_PLAN.md).

## Approved interface patterns

| Surface | Design |
|---|---|
| Personnel | Table by default, optional cards, profile inspector and full profile. Application management supports table and Kanban. |
| Fleet Command Center | Filters and vehicle list left, central map, selected details right. Collapsible panels and fullscreen. Street map default, optional satellite. Separate vehicle availability, trip, movement and connection states. A smaller viewport may collapse side panels while preserving access. |
| Executive dashboard | Executive command view with tabs and modular customizable widgets. Shared filters, drill-down, reports and saved preferences follow role scope. |
| AI workspace and quick assistant | Same components, typography and palette as the rest of the product. Show operating mode, approvals, execution state and data provenance clearly. |
| Business documents | Modern corporate layout, company branding, Arabic/English templates, white A4 printing where applicable, and ink-saving output. Historical issues preserve their own branding, data and template snapshot. Present final production templates to the owner for approval before release. |

## Personnel card

Vertical, double-sided, **54 × 85.6 mm**. Display company branding, approved photo, name, job title, internal code, branch and validity. Place QR verification on the back. National identity numbers stay off the printed card and out of QR verification. Review actual-size printing, two-sided alignment, Arabic/English rendering and the final template before release.

| Card role accent | Value |
|---|---|
| Administrator | `#171717` |
| Manager | `#7055A5` |
| Warehouse Staff | `#B7791F` |
| Driver | `#0F766E` |
| Finance | `#315D87` |
| Purchasing | `#475569` |
| Sales | `#A34545` |

Accents identify the approved presentation role. Account privileges come from backend authorization.
