# 02 · Module Interface Map

**Goal:** four backend developers work in parallel without turning the monolith into spaghetti.
**Rule #1:** a module never touches another module's tables, repositories or entities. It only calls that module's **Facade** (its public `api` package).

## 1. Package layout (per module)

```
com.distribumind.modules.<module>/
  api/        <- PUBLIC: Facade interface + public DTOs/records + enums used by others
  internal/   <- PRIVATE (package-private where possible)
     web/         controllers + request DTOs
     service/     application services (@Transactional)
     domain/      entities, state machines, policies
     repository/  Spring Data JPA
```

Other modules may import **only** `com.distribumind.modules.<other>.api.*`.
This is enforced by an ArchUnit test (section 6) that fails the build.

## 2. Modules and their public facades

| Module | Facade (public API) | Key methods |
|---|---|---|
| **auth** | `AuthFacade` | `currentUser()`, `hasRole()` |
| **catalog** | `CatalogFacade` | `getProduct(id)`, `getProducts(ids)`, `requireActive(id)` |
| **procurement** | `ProcurementFacade` | `getPoItemsForReceipt(poId)`, `applyReceipt(poItemId, acceptedQty)` |
| **inventory** | `InventoryFacade` | `postReceipt(cmd)`, `available(productId, warehouseId)`, `reserve(ref, lines)`, `releaseReservation(ref)`, `issue(ref, lines)` returns unit costs, `restock(ref, lines)`, `dispatchTransfer(id)`, `receiveTransfer(id)`, `adjust(cmd)`, `avgCost(productId, warehouseId)` |
| **customers** | `CustomerFacade` | `getCustomer(id)`, `requireActive(id)`, `isAssignedTo(customerId, userId)`, `creditLimit(id)`, `paymentTerms(id)` |
| **pricing** | `PricingFacade` | `quote(customerId, productId, qty, date)` returns price + source list |
| **sales** | `SalesFacade` | `getOrder(id)`, `getFulfilmentItemsForInvoicing(orderId)`, `markInvoiced(soItemId, qty)`, `getSoldItem(soItemId)`, `markReturned(soItemId, qty)`, `getFulfilledOrder(id)` |
| **finance** | `FinanceFacade` | `createInvoiceFromFulfilments(orderId, itemIds)`, `issueCreditNote(returnId, amount)`, `outstanding(customerId)` |
| **delivery** | `DeliveryFacade` | `isOrderInActivePlan(orderId)`, `onTimeStats(period)` |
| **returns** | (none needed, nobody calls it) | |
| **planning / analytics** | `AnalyticsFacade`, `ScenarioFacade` | called only by its own controllers and the AI client |
| **audit** | `AuditFacade` | `record(action, entityType, entityId, summary, before, after)` |
| **notifications** | `NotificationFacade` | `notify(userId/role, type, message)` |
| **common** | (shared kit) | `Money`, `DocumentNumberService`, `IdempotencyService`, `AppException` + `ErrorCode`, `PageRequest/PageResponse`, `SettingsService` |

> `DocumentNumberService`, `IdempotencyService` and `SettingsService` live in `common` and are allowed everywhere. They use the `document_sequences`, `idempotency_keys` and `system_settings` tables.

## 3. Allowed dependencies (who may call whom)

Read as: **row module → may call → column module facade**.

| ↓ calls → | catalog | procure | inventory | customers | pricing | sales | finance | delivery | audit |
|---|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| **procurement** | ✔ | – | ✔ | | | | | | ✔ |
| **inventory** | ✔ | | – | | | | | | ✔ |
| **customers** | | | | – | | | | | ✔ |
| **pricing** | ✔ | | | ✔ | – | | | | ✔ |
| **sales** | ✔ | | ✔ | ✔ | ✔ | – | port ⚠ | | ✔ |
| **finance** | | | | ✔ | | ✔ | – | | ✔ |
| **delivery** | | | | ✔ | | ✔ | | – | ✔ |
| **returns** | ✔ | | ✔ | | | ✔ | ✔ | | ✔ |
| **analytics / planning** | read-only queries (see §5) | | | | | | | | |

Anything not ticked is **forbidden**. Notifications can be called from inventory, finance and delivery.

### ⚠ The one cycle: Sales ↔ Finance

Confirming an order needs the customer's credit exposure (Finance). Creating an invoice needs fulfilled items (Sales).
Solved with dependency inversion:

```java
// in sales/api
public interface CreditExposurePort {
    BigDecimal exposure(UUID customerId);   // unpaid invoice balances
}
// finance implements it:  class FinanceCreditExposureAdapter implements CreditExposurePort
// sales depends only on the interface it owns, finance depends on SalesFacade.
```
Exposure = `CreditExposurePort.exposure()` (unpaid invoices) + confirmed-but-not-invoiced orders (computed inside Sales). That is exactly BR-33.

## 4. Transactions across modules

- One request = one database transaction, started by the **application service** of the module that owns the use case.
- Facade methods use `@Transactional(propagation = REQUIRED)`, so they join the caller's transaction. If anything fails, everything rolls back (BR-63).
- Never catch-and-swallow an exception from another module's facade inside a posting use case.

### Who owns which use case (orchestrators)

| Use case | Orchestrator (owns `@Transactional`) | Calls |
|---|---|---|
| Post goods receipt | `procurement.PostGoodsReceiptService` | InventoryFacade.postReceipt → ProcurementFacade (PO qty) → Audit |
| Confirm sales order | `sales.ConfirmSalesOrderService` | CustomerFacade, PricingFacade.quote, CreditExposurePort, InventoryFacade.reserve, Audit |
| Fulfil order | `sales.FulfilSalesOrderService` | InventoryFacade.issue (lock + unit costs) → create fulfilment + items → Audit |
| Create invoice | `finance.CreateInvoiceService` | SalesFacade.getFulfilmentItemsForInvoicing → create invoice + items → SalesFacade.markInvoiced |
| Allocate payment | `finance.AllocatePaymentService` | own tables only (+ Audit) |
| Approve return | `returns.ApproveReturnService` | SalesFacade.getSoldItem / markReturned, InventoryFacade.restock, FinanceFacade.issueCreditNote |
| Dispatch / receive transfer | `inventory.TransferService` | own tables + Audit |
| Run scenario | `planning.RunScenarioService` | read-only analytics queries (no writes outside scenario tables) |
| Explain scenario | `planning.ExplainScenarioService` | `AiServiceClient` (no personal data) |

## 5. Special cases

- **Analytics / planning** may run **read-only** SQL/JPQL over posted data from any module (they need joins across everything). They live in their own `ReadRepository` classes, use `@Transactional(readOnly = true)` and must never write to another module's tables.
- **Audit**: written through `AuditFacade` (or a Spring `ApplicationEvent` listened by audit). Business code must not insert into `audit_events` directly.
- **Stock locking:** only `InventoryFacade` may `SELECT ... FOR UPDATE` on `stock_balances`. Sales never reads stock tables directly (BR-15, BR-30).
- **Money / quantities:** `BigDecimal` only, rounding `HALF_UP`, 2 decimals for money (BR-06).

## 6. Enforcement (add on day 1)

```java
@AnalyzeClasses(packages = "com.distribumind")
class ArchitectureTest {
  @ArchTest static final ArchRule modules_only_use_other_modules_api =
    noClasses().that().resideInAPackage("..modules.(*)..")
      .should().dependOnClassesThat(
         resideInAPackage("..modules.(*).internal..")
         .and(not(resideInSamePackageAsCaller())));   // implement with a custom condition

  @ArchTest static final ArchRule controllers_do_not_use_repositories =
    noClasses().that().resideInAPackage("..internal.web..")
      .should().dependOnClassesThat().resideInAPackage("..internal.repository..");
}
```
Add `com.tngtech.archunit:archunit-junit5` to the test dependencies. The custom "same module" condition is about 15 lines; whoever owns the skeleton (Nour) writes it once.

## 7. Ownership (suggested)

| Backend dev | Modules |
|---|---|
| Nour | auth, common, audit, notifications, delivery, returns |
| Juliana | catalog, procurement, inventory, planning/analytics queries |
| Fatma + Ahmed | customers, pricing, sales, finance, scenario engine |

The owner of a module is the only person who changes its `api` package. Anyone who needs a new facade method opens a small PR to the owner. Frontend (Rahma) never needs to know any of this: she uses the OpenAPI contract only.
