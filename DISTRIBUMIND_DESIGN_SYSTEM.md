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

## Stage 2 shared component implementation

`Frontend/src/corporate.css` is the Corporate Premium shared presentation layer. It adopts existing workspace component classes so module routes and workflows use one visual contract. Inter and Cairo remain bundled locally and selected by the locale provider. The design scale uses 4, 8, 12, 16, 24 and 32 px spacing, 14 px body text, 24–30 px page titles, 18 px section headings, 40 px standard controls, 32 px compact actions, 7 px surfaces and 5 px controls. The desktop sidebar is 248 px with a 68 px collapsed state; at 900 px the navigation becomes off-canvas. The 60 px header contains navigation, breadcrumb, language, notification and account controls. Workspace surfaces use a subtle single border and minimal shadow, with a stronger shadow for overlays only.

| Semantic state | Foreground | Surface | Use |
|---|---|---|---|
| Success | `#176447` | `#E8F4EC` | Completed or positive verified workflow status |
| Warning | `#835318` | `#FFF3DA` | Review, low stock, conditional uncertainty |
| Danger | `#A12F35` | `#FBECEE` | Shortage, failure, adverse exposure |
| Information | `#315D87` | `#E6EFF8` | Active decisions and informational evidence |
| Neutral | `#536579` | `#EDF1F5` | Unavailable, inactive and ordinary context |

Pair all states with explicit text. Historical and forecast series use solid navy and dashed steel blue. Risk shortage bars and unmet-demand histograms use danger color; ordinary capacity and cost charts use steel blue. Preserve underlying units, source values and nulls. `useReportFormat()` uses the accepted i18n formatting contract for display values and Cairo chart dates. Canonical date inputs and API parameters remain unchanged.

### Reusable component inventory

| Component family | Existing implementation | Shared presentation / interaction |
|---|---|---|
| Navigation and account | `app/Shell.jsx`, `LanguageSwitcher` | Compact grouped sidebar, searchable bilingual destinations, mirrored active edge, responsive menu, keyboard Escape and focus restoration, existing authorization |
| Buttons, controls and filters | `.primary-button`, `.secondary-button`, `.icon-button`, `.bi-primary`, `.bi-secondary`, search and filter classes | Common control height, action hierarchy, focus ring, disabled state and wrap |
| Master record editor | `ModulePage.jsx` | Localized controls, keyboard-focused dialog, Tab boundary, Escape closes draft; existing save rules |
| Specialized workflows | Existing procurement, receipt, sales, finance, inventory, delivery and return dialogs | Shared field/control and surface rules; existing approval and validation behavior |
| Tables and pagination | `.data-table`, `.table-scroll`, report `Table` | Semantic columns, readable row density, alternating rows, labeled scrollable region, numeric alignment and focus |
| Metrics and summaries | `WorkspacePrimitives`, Dashboard metric groups, report `Metrics`, risk and scenario groups | Shared surfaces, readable hierarchy and localized numbers |
| Analytical charts | `reportUi.Trend`, ForecastTrend, dashboard, simulation, risk histograms | Locale-aware axes/tooltips, semantic colors, dashed forecast series, uncertainty retained |
| Loading, empty and error states | `.workspace-empty`, `.bi-empty`, `.chart-skeleton`, `.module-error`, `.workspace-error` | Shared spacing, semantic palette and accessible status labels |
| Notifications, detail panels | Existing notification and invoice preview components | Shared controls and overlay styling; raw authored content and immutable document unchanged |

The shared design layer covers existing module structure. Transaction-specific wording, full domain localization, progressive workflow redesign and final printable document templates remain subject to later owner approvals.

## Approved interface patterns

| Surface | Design |
|---|---|
| Personnel | Table by default, optional cards, profile inspector and full profile. Application management supports table and Kanban. |
| Fleet Command Center | Filters and vehicle list left, central map, selected details right. Collapsible panels and fullscreen. Street map default, optional satellite. Separate vehicle availability, trip, movement and connection states. A smaller viewport may collapse side panels while preserving access. |
| Executive dashboard | Executive command view with tabs and modular customizable widgets. Shared filters, drill-down, reports and saved preferences follow role scope. |
| AI workspace and quick assistant | Same components, typography and palette as the rest of the product. Show operating mode, approvals, execution state and data provenance clearly. |
| Business documents | Modern corporate layout, company branding, Arabic/English templates, white A4 printing where applicable, and ink-saving output. Historical issues preserve their own branding, data and template snapshot. Present final production templates to the owner for approval before release. |

## Phase 3.0-E academic interface requirements

- **Passwordless sign-in and registration.** Use the existing Corporate Premium layout and a clean four-box OTP presentation, with a clearly labeled email-or-phone step, accessible labels, keyboard and paste support, and expiry, retry and resend states. Make the isolated Mock OTP mode unmistakable. Present the final authentication designs to the owner before implementation.
- **Notification Management.** Show the targeting method, audience preview and deduplicated recipients before confirmation, then title, priority and delivery history. Restrict management to ADMIN and SUPER_ADMIN. Present notifications and read/unread status through the standard interface for ordinary users.
- **Products and stock.** Keep the description visible in product create, edit, list and details. Separate sellable, reserved and available quantities and use a scoped warehouse breakdown. Label held, non-sellable and in-transit values clearly. Apply existing accessible loading, empty and unavailable presentations.
- **KPI navigation.** Use accessible links or buttons on actionable cards, with clear destination and matching scope/filter. Show stock alerts at SKU and warehouse level, distinguishing low, out, held and unknown values.
- **Purchase Order details.** Use separate order summary, line details and receiving sections. Show quantities, unit cost, subtotal, receiving progress, remaining supplier commitment and warehouse receiving authority as distinct values. Place corrections and replacements in a labeled expandable section. Review problematic separators, encoding and similar dialogs without changing the underlying rules.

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
