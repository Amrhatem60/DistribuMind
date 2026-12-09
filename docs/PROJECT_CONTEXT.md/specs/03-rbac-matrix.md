# 03 · RBAC Matrix

**Status:** Proposed. Based on PRD 5.3, the API catalogue (section 09) and BR-25, 27, 36, 59. Team to confirm cells marked ❓.
**Roles (fixed endpoint policies):** `ADMIN`, `MANAGER`, `PURCHASING`, `WAREHOUSE`, `SALES_REP`, `FINANCE`, `DELIVERY` (driver), `DELIVERY_COORDINATOR`.
A user can have several roles (`user_roles`). Permissions are the **union**.

**Legend:** `R` read · `C` create · `U` update · `X` run an action (state transition) · `–` no access · `own` = only records assigned to the user (record scope)

## 1. Role × Resource

| Resource / endpoint group | ADMIN | MANAGER | PURCHASING | WAREHOUSE | SALES_REP | FINANCE | DELIVERY |
|---|---|---|---|---|---|---|---|
| Auth (`/auth/*`) | all authenticated users | | | | | | |
| Users & roles | CRUD + assign roles | – | – | – | – | – | – |
| System settings | CRU | R | – | – | – | – | – |
| Products, categories, units | CRU | CRU | R | R | R | R | R |
| Suppliers | R | R | CRU | R | – | R | – |
| Purchase orders | R | R, **X approve**, X cancel | C U (draft), X submit, X cancel (draft) | R | – | R | – |
| Goods receipts | – | R | R | C, **X post** | – | – | – |
| Warehouses | CRU | R | R | R | R | R | R |
| Stock balances / movements | R | R | R | R | R (balances only) | R | – |
| Stock adjustments | – | C | – | C (reason required) | – | – | – |
| Stock transfers | – | R | – | C, X dispatch, X receive, X cancel | – | – | – |
| Reorder rules / alerts | – | CRU | R | CRU | – | – | – |
| Customers | – | CRU | R | – | CRU **own** | R, U credit limit only | R (address) |
| Price lists | – | CRU | R | – | R | R | – |
| Price override / discount above limit | – | **X approve** | – | – | request only | – | – |
| Sales orders | – | CRU, X confirm, X cancel | – | R | CRU **own**, X confirm, X cancel (own) | R | R |
| Fulfilment | – | R | – | **C, X post** | R own | R | R |
| Credit status / exposure | – | R | – | – | R own | R | – |
| Credit overrides | – | **C** | – | – | – | R | – |
| Invoices | – | R | – | – | R own | CRU, **X issue**, X void | – |
| Payments & allocations | – | R | – | – | – | CRU, **X allocate** | – |
| Vehicles | – | R | – | R | – | – | CRU |
| Delivery plans & stops | – | R, X dispatch | – | R | – | R | R assigned plan, X assigned stop outcome |
| Returns | – | R | – | C, X inspect, X receive | R own ❓ (request?) | X approve | – |
| Demand plans | – | CRX | CRX | – | – | – | – |
| Analytics / dashboard | R | R | – | R (stock part) ❓ | – | R | – |
| Scenarios + AI explain | – | CRX | – | – | – | – | – |
| Audit events | R | R | – | – | – | – | – |
| Notifications | own | own | own | own | own | own | own |

## 2. Record-scope rules (BR-27, BR-59)

| Rule | Where checked |
|---|---|
| `SALES_REP` sees/edits only customers where `customers.sales_rep_id = currentUser.id` | `CustomerFacade.isAssignedTo()` used by `RecordScopeChecker` |
| `SALES_REP` sees only orders, invoices, deliveries and returns of **their** customers | repository queries add `AND customer.sales_rep_id = :userId` |
| `DELIVERY` sees only delivery plans where `driver_user_id = currentUser.id` and can update only assigned stops. An explicitly assigned `DELIVERY_COORDINATOR` can read plans, plan/assign/dispatch/cancel/complete them, and manage vehicles. The backend applies scope before filters and pagination. | `DeliveryPlanController`, `DeliveryPlanService`, `DeliveryPlanRepository`, `VehicleController` |
| Users see only their own notifications | `NotificationService` |

V26 registers the coordinator role without assigning it to any account. Admins retain the existing audited role-management process. Coordinator order/fulfilment reads support planning. Drivers use assigned stops for the information they need. Warehouse and Finance retain existing plan read access. Admin and Manager can access workspace analytics and their own assistant conversations. Manager-only assistant scenario context uses the caller’s latest calculated model. The standalone scenario workspace retains manager-wide visibility.
| `MANAGER`, `ADMIN`, `FINANCE` see all records (within their module access) | no filter |

Scope is applied **in the query** (not after loading), so lists and pagination stay correct.

## 3. Business-rule permissions (extra checks on top of the role)

| Action | Who | Rule |
|---|---|---|
| Approve PO | MANAGER | BR-10 |
| Change credit limit | MANAGER or FINANCE, always audited | BR-36 |
| Credit override | MANAGER | BR-36 |
| Price override, discount above `max_discount_pct` | request by SALES_REP, approval by MANAGER, audited | BR-23, 25 |
| Stock adjustment / reversal | WAREHOUSE or MANAGER, reason mandatory, audited | BR-16 |
| Void invoice | FINANCE, only if nothing paid | BR-38 |
| Override vehicle capacity | only if `allow_vehicle_overload_override = true` and role MANAGER | BR-46 |
| Deactivate user / master record | ADMIN (users), owner role for others; never delete | BR-03, 60 |

## 4. How to implement in Spring Security

```java
// role names without the ROLE_ prefix in the DB; Spring adds it
@PreAuthorize("hasAnyRole('SALES_REP','MANAGER')")
@PostMapping("/sales-orders/{id}/confirm")
public ... confirm(@PathVariable UUID id) { ... }

// record scope inside the service
recordScopeChecker.assertCanAccessCustomer(currentUser, order.customerId());
```

- One `RecordScopeChecker` bean in `common` (calls facades, never repositories of other modules).
- Return `403 FORBIDDEN` for role failures and `403 RECORD_SCOPE_DENIED` (or `404` to avoid leaking existence ❓) for scope failures.
- Frontend route guards hide menus by role, but the backend is the only real enforcement (BR-59).
- **Required test per endpoint group:** one allowed role passes, one forbidden role gets 403, and a SALES_REP cannot read another rep's customer.

## 5. Demo users to seed (password hashed with BCrypt)

| Email | Role |
|---|---|
| admin@distribumind.test | ADMIN |
| manager@distribumind.test | MANAGER |
| purchasing@distribumind.test | PURCHASING |
| warehouse@distribumind.test | WAREHOUSE |
| rep1@distribumind.test, rep2@distribumind.test | SALES_REP (two reps, to demo record scope) |
| finance@distribumind.test | FINANCE |
| delivery@distribumind.test | DELIVERY |


## Phase 3.0-A record scope

Use the repository-root Phase 3.0-A authorization matrix for current endpoint policies and approval evidence. Each capability is evaluated for its action and resource. Combined roles still require live record relationships and independent approval.

- Admin manages assignment terms and operational activation. Global Manager approves commercial plans. Warehouse execution requires active WAREHOUSE authority and live membership at the operational site. Local primary approval is a warehouse assignment and does not grant the enterprise MANAGER role.
- Purchasing may propose receiving quantities for assigned operational sites. Warehouse staff operate on the remainder of approved allocations at their assigned site. Sales-only availability exposes one selected product-site quantity. Finance retains authorized financial oversight. Transfers require source primary release and destination posting authority.
- A coordinator can plan or act on plans within linked warehouse scope. A driver can read assigned plans and update their own stops. Delivery oversight does not confer stop posting. Admin, Manager or Finance oversight is applied only to the endpoints listed in the Phase 3.0-A matrix.
- Live assignment and role changes affect subsequent requests even with an existing access token. Prior assistant messages remain subject to current context entitlement.


V33 dispatch requires the DELIVERY_COORDINATOR capability and live operational assignment at every linked warehouse. Manager oversight does not grant dispatch authority. A coordinator who holds additional roles is still subject to both vehicle capacity limits. Authorized catalog and vehicle users verify measurements through the existing master record workflows.
