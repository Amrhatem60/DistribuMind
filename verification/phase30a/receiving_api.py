from concurrent.futures import ThreadPoolExecutor
from uuid import uuid4
import threading
import json
from http.server import BaseHTTPRequestHandler, HTTPServer


def verify_receiving(api, sql, db, run, account, admin, sites, staff):
    purchaser_id, purchasing = account("purchasing", ["PURCHASING", "MANAGER"])
    _, reviewer = account("commercial", ["MANAGER"])
    for site in sites:
        api("POST", f"/api/v1/warehouses/{site}/assignments", admin,
            {"userId": purchaser_id, "reason": "Receiving allocation fixture"})
    supplier, unit, category, product = [str(uuid4()) for _ in range(4)]
    sql(db, f"""
        INSERT INTO suppliers(id,name) VALUES ('{supplier}','Receiving fixture');
        INSERT INTO units(id,code,name) VALUES ('{unit}','{run}','pieces');
        INSERT INTO categories(id,name) VALUES ('{category}','Category-{run}');
        INSERT INTO products(id,sku,name,unit_id,category_id) VALUES
        ('{product}','{run}','Product-{run}','{unit}','{category}');""")
    orders = "/api/v1/purchase-orders"
    receipts = "/api/v1/goods-receipts"
    def draft():
        return api("POST", orders, purchasing, {"supplierId": supplier, "orderDate": "2026-12-01",
                   "items": [{"productId": product, "quantity": 10, "unitCost": 5}]}, (201,))[1]
    po = draft()
    order = orders + "/" + po["id"]
    line = po["items"][0]["id"]
    def propose(rows, previous=None, expected=(201,)):
        return api("POST", order + "/receiving-plans", purchasing, {"reason": "Planned receiving split",
                   "expectedRevision": previous, "defaultWarehouseId": sites[0],
                   "allocations": [{"lineId": line, "warehouseId": site, "quantity": quantity}
                                   for site, quantity in rows]}, expected)[1]
    api("POST", order + "/submit", purchasing, expected=(409,))
    propose([(sites[0], 11)], expected=(409,))
    plan = propose([(sites[0], 4), (sites[1], 6)])
    api("POST", order + "/submit", purchasing)
    api("POST", order + "/approve", purchasing, expected=(409,))
    api("POST", order + "/approve", reviewer)
    for i, quantity in enumerate([4, 6]):
        item = api("GET", order, staff[i][1])[1]["items"][0]
        assert item["quantity"] == quantity and item["unitCost"] is None
        assert api("GET", order + "/receiving-balances", staff[i][1])[1] == [
            {"lineId": line, "warehouseId": sites[i], "remaining": quantity}]
    def receipt(site, quantity, token, expected=(201,)):
        return api("POST", receipts, token, {"purchaseOrderId": po["id"], "warehouseId": site,
                   "receivedDate": "2026-12-02", "items": [{"purchaseOrderItemId": line,
                   "receivedQuantity": quantity}]}, expected)[1]
    receipt(sites[0], 1, purchasing, (403,))
    receipt(sites[1], 1, staff[0][1], (404,))
    receipt(sites[0], 5, staff[0][1], (409,))
    candidates = [receipt(sites[0], 3, staff[0][1])["id"] for _ in range(2)]
    barrier = threading.Barrier(2)
    def post(receipt_id):
        barrier.wait(timeout=5)
        return api("POST", receipts + "/" + receipt_id + "/post", staff[0][1], expected=(200,409))[0]
    with ThreadPoolExecutor(2) as pool:
        assert sorted(pool.map(post,candidates)) == [200,409]
    assert api("GET", order + "/receiving-balances", staff[0][1])[1][0]["remaining"] == 1
    api("GET", receipts + "/" + candidates[0], staff[1][1], expected=(404,))
    page = api("GET", receipts + "?size=1", staff[1][1])[1]
    assert page["totalElements"] == 0 and page["content"] == []
    ledger = "/api/v1/inventory/movements?page=0&size=20&sort=createdAt,desc"
    buyer_id, buyer = account("ledger", ["PURCHASING"])
    empty = api("GET", ledger, buyer)[1]
    assert empty["content"] == [] and empty["totalElements"] == 0
    api("POST", f"/api/v1/warehouses/{sites[0]}/assignments", admin,
        {"userId": buyer_id, "reason": "Verify assigned-site ledger"})
    visible = api("GET", ledger, buyer)[1]
    assert visible["totalElements"] == 1
    assert [(r["warehouseId"], r["quantityDelta"]) for r in visible["content"]] == [(sites[0], 3)]
    assert api("GET", ledger, staff[1][1])[1]["totalElements"] == 0
    print("PASS exact Purchasing all-filter movement request, zero and one membership, posted delta and peer count")
    amendment = propose([(sites[0], 2), (sites[1], 5)], plan)
    api("POST", order + "/receiving-plans/" + amendment + "/approve", purchasing, expected=(409,))
    old = receipt(sites[1], 1, staff[1][1])["id"]
    api("POST", receipts + "/" + old + "/post", staff[1][1])
    api("POST", order + "/receiving-plans/" + amendment + "/approve", reviewer, expected=(409,))
    revision = propose([], amendment)
    api("POST", order + "/receiving-plans/" + revision + "/approve", reviewer, expected=(204,))
    receipt(sites[1], 1, staff[1][1], (404,))
    assert api("GET", order + "/receiving-balances", staff[0][1])[1][0]["remaining"] == 6
    # A migrated historical receipt has no plan association. Only its unreceived remainder is allocatable.
    legacy, legacy_line, historical = [str(uuid4()) for _ in range(3)]
    sql(db, f"""
        BEGIN;
        INSERT INTO purchase_orders(id,po_number,supplier_id,order_date,status)
            VALUES ('{legacy}','LEGACY-{run}','{supplier}','2026-12-01','PARTIALLY_RECEIVED');
        INSERT INTO purchase_order_items(id,purchase_order_id,product_id,quantity,unit_cost,line_total)
            VALUES ('{legacy_line}','{legacy}','{product}',10,5,50);
        INSERT INTO goods_receipts(id,receipt_number,purchase_order_id,received_date,warehouse_id,status,created_at,updated_at)
            VALUES ('{historical}','LEGACY-{run}','{legacy}','2026-12-02','{sites[0]}','POSTED',now(),now());
        INSERT INTO goods_receipt_items(id,goods_receipt_id,purchase_order_item_id,received_quantity,accepted_quantity)
            VALUES (gen_random_uuid(),'{historical}','{legacy_line}',4,3);
        COMMIT;
    """)
    legacy_order = orders + "/" + legacy
    legacy_plan = legacy_order + "/receiving-plans"
    _, sales = account("availability-sales", ["SALES_REP"])
    stock = "/api/v1/inventory/balances"
    assert api("GET", stock, sales)[1] == []
    availability = api("GET", f"{stock}?productId={product}&warehouseId={sites[0]}", sales)[1]
    assert availability == [{"productId": product, "warehouseId": sites[0], "availableQuantity": 3}]
    api("GET", ledger, sales, expected=(403,))
    print("PASS Sales availability is product/site-specific and only exposes available quantity")
    original = api("GET", receipts + "/" + historical, staff[0][1])[1]["items"][0]
    assert original["receivedQuantity"] == 4 and original["acceptedQuantity"] == 3
    api("GET", legacy_order, staff[1][1], expected=(404,))
    request = {"purchaseOrderId": legacy, "warehouseId": sites[1], "receivedDate": "2026-12-03",
               "items": [{"purchaseOrderItemId": legacy_line, "receivedQuantity": 6}]}
    api("POST", receipts, staff[1][1], request, (404,))
    payload = {"reason": "Allocate outstanding legacy units", "allocations": [
        {"lineId": legacy_line, "warehouseId": sites[1], "quantity": 10}]}
    api("POST", legacy_plan, purchasing, payload, (409,))
    payload["allocations"][0]["quantity"] = 6
    approved = api("POST", legacy_plan, purchasing, payload, (201,))[1]
    api("POST", receipts, staff[1][1], request, (404,))
    api("POST", legacy_plan + "/" + approved + "/approve", purchasing, expected=(409,))
    api("POST", legacy_plan + "/" + approved + "/approve", reviewer, expected=(204,))
    api("POST", receipts, admin, request, (403,))
    receipt_id = api("POST", receipts, staff[1][1], request, (201,))[1]["id"]
    api("POST", receipts + "/" + receipt_id + "/post", staff[1][1])
    assert api("GET", legacy_order, reviewer)[1]["status"] == "RECEIVED"
    assert sql(db, f"SELECT receiving_plan_id IS NULL FROM goods_receipts WHERE id='{historical}'") == "t"
    after = api("GET", receipts + "/" + historical, staff[0][1])[1]["items"][0]
    assert after["receivedQuantity"] == 4 and after["acceptedQuantity"] == 3
    next_revision = propose([], revision)
    pending_receipt = receipt(sites[0], 1, staff[0][1])["id"]
    race = threading.Barrier(3)

    def attempt(path, token, expected):
        race.wait(timeout=5)
        return api("POST", path, token, expected=expected)[0]

    with ThreadPoolExecutor(3) as pool:
        post_result = pool.submit(attempt, f"{receipts}/{pending_receipt}/post", staff[0][1], (200, 409))
        approvals = [pool.submit(attempt, f"{order}/receiving-plans/{next_revision}/approve", reviewer, (204, 409))
                     for _ in range(2)]
        posted = post_result.result(timeout=15)
        statuses = sorted(response.result(timeout=15) for response in approvals)
    assert (posted, statuses) in [(200, [409, 409]), (409, [204, 409])]
    remain = api("GET", order + "/receiving-balances", staff[0][1])[1][0]["remaining"]
    assert remain == (5 if posted == 200 else 6)

    employee, actor = account("receipt-revoke-race", ["WAREHOUSE"])
    terms = api("POST", f"/api/v1/warehouses/{sites[0]}/assignments", admin,
                {"userId": employee, "reason": "Concurrent posting and revocation fixture"})[1]
    assignment_id = next(term["id"] for term in terms if term["userId"] == employee and not term["endsAt"])
    candidate = receipt(sites[0], 1, actor)["id"]
    race = threading.Barrier(2)
    with ThreadPoolExecutor(2) as pool:
        def revoke():
            race.wait(timeout=5)
            return api("POST", f"/api/v1/warehouses/{sites[0]}/assignments/{assignment_id}/revoke",
                       admin, {"reason": "Retire fixture authority"})[0]
        attempted = pool.submit(attempt, f"{receipts}/{candidate}/post", actor, (200, 404))
        revoked = pool.submit(revoke)
        assert revoked.result(timeout=15) == 200
        executed = attempted.result(timeout=15)
    api("POST", f"{receipts}/{candidate}/post", actor, expected=(404,))
    assert api("GET", order + "/receiving-balances", staff[0][1])[1][0]["remaining"] == (
        remain - (1 if executed == 200 else 0))
    print("PASS concurrent amendment, duplicate approvals and receipt; concurrent revocation and posting preserve caps")
    print("PASS legacy approved remainder, immutable historical receipt, independent approval and Admin receipt denial")
    verify_scoped_reports(api, sql, db, run, sites, product, buyer, staff[0][1], reviewer)
    print("PASS line splits, independent approval, worker quantities, partial receipt, concurrent cap, stale amendment and header default")

def verify_scoped_reports(api, sql, db, run, sites, product, buyer, receiver, reviewer):
    names = [f"Reporting Own {run}", f"Reporting Peer Sentinel {run}"]
    sql(db, f"""
        BEGIN;
        UPDATE warehouses SET name='{names[0]}' WHERE id='{sites[0]}';
        UPDATE warehouses SET name='{names[1]}' WHERE id='{sites[1]}';
        INSERT INTO stock_movements(id,product_id,warehouse_id,movement_type,quantity_delta,reference_type,created_at)
        VALUES (gen_random_uuid(),'{product}','{sites[0]}','ISSUE_OUT',-2,'REPORT_TEST','2026-11-03T12:00:00Z'),
               (gen_random_uuid(),'{product}','{sites[1]}','ISSUE_OUT',-971,'REPORT_TEST','2026-11-03T12:00:00Z');
        COMMIT;
    """)
    period = "from=2026-11-03&to=2026-11-03"
    demand = "/api/v1/inventory/demand-plan"
    params = f"?{period}&coverageDays=30"
    scoped = api("GET", demand + params, buyer)[1]
    assert [(row["warehouseId"], row["totalDemand"]) for row in scoped] == [(sites[0], 2)]
    assert api("GET", demand + params + "&warehouseId=" + sites[1], buyer)[1] == []
    manager_rows = api("GET", demand + params, reviewer)[1]
    assert {row["warehouseId"]: row["totalDemand"] for row in manager_rows if row["productId"] == product} == {
        sites[0]: 2, sites[1]: 971}
    reports = "/api/v1/analytics/inventory"
    for report in ("stockout-frequency", "forecast-vs-actual"):
        assert api("GET", f"{reports}/{report}?{period}&warehouseId={sites[1]}", receiver)[1] == []
    api("GET", f"{reports}/turnover?{period}", receiver)
    api("GET", f"/api/v1/analytics/dashboard?{period}", receiver, expected=(403,))

    seen = []

    class MockProvider(BaseHTTPRequestHandler):
        def do_POST(self):
            if self.path != "/ai/demand-insights":
                self.send_error(404)
                return
            payload = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
            seen.append(payload)
            summary = ", ".join(row["warehouseName"] for row in payload["business_data"]["rows"])
            content = json.dumps({"explanation": summary, "source": "simulated", "simulated": True}).encode()
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(content)))
            self.end_headers()
            self.wfile.write(content)

        def log_message(self, *args):
            pass

    with HTTPServer(("127.0.0.1", 18862), MockProvider) as server:
        provider = threading.Thread(target=server.serve_forever, daemon=True)
        provider.start()
        try:
            result = api("GET", demand + "/insights" + params, buyer)[1]
            assert result["source"] == "simulated" and result["explanation"] == names[0]
            assert len(seen) == 1
            assert len(seen[0]["business_data"]["rows"]) == 1
            assert names[1] not in json.dumps(seen)
            assert seen[0]["business_data"]["rows"][0]["totalDemand"] == 2
            empty = api("GET", demand + "/insights" + params + "&warehouseId=" + sites[1], buyer)[1]
            assert empty["source"] == "local" and len(seen) == 1
        finally:
            server.shutdown()
            provider.join(timeout=5)
    print("PASS scoped report totals, explicit peer filters, dashboard denial and captured mock AI payload/output")
