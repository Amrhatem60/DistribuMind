"""Authenticated warehouse organization regression on the guarded local verification instance."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import json
import os
import re
import secrets
import subprocess
import sys
import threading
from time import monotonic, sleep
from urllib.error import HTTPError
from urllib.request import Request, urlopen
from uuid import uuid4

ROOT = Path(__file__).resolve().parents[2]
ORIGIN = "http://127.0.0.1:18861"
PSQL = Path(os.environ.get("ProgramFiles", "C:/Program Files")) / "PostgreSQL/17/bin/psql.exe"


def sql(database, statement):
    result = subprocess.run(
        [PSQL, "-X", "-At", "-v", "ON_ERROR_STOP=1", "-h", "127.0.0.1", "-p", "55461",
         "-U", "phase30a", "-d", database], input=statement, text=True, capture_output=True)
    if result.returncode:
        raise RuntimeError("Disposable SQL fixture failed")
    return result.stdout.strip()


def api(method, path, token=None, body=None, expected=(200,)):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    req = Request(ORIGIN + path, method=method, headers=headers,
                  data=json.dumps(body).encode() if body is not None else None)
    try:
        response = urlopen(req, timeout=20)
    except HTTPError as exc:
        response = exc
    with response:
        status, raw = response.status, response.read()
    if status not in expected:
        raise AssertionError(f"{method} {path}: expected {expected}, got {status}")
    return status, json.loads(raw) if raw else None


def guarded_database():
    db = (ROOT / "artifacts/phase30a-api-db.txt").read_text(encoding="utf-8-sig").strip()
    directory = (ROOT / "artifacts/phase30a-pg-path.txt").read_text(encoding="utf-8-sig").strip()
    if not re.fullmatch(r"phase30a_api_[0-9a-f]{8}", db):
        raise RuntimeError("Unexpected database")
    identity = sql(db, "select current_user,inet_server_port(),current_database(),current_setting('data_directory');")
    if identity != f"phase30a|55461|{db}|{Path(directory).as_posix()}":
        raise RuntimeError("Disposable cluster guard failed")
    return db


def main():
    db = guarded_database()
    run = uuid4().hex[:12]
    password = secrets.token_urlsafe(24)
    email = f"admin-{run}@phase30a.test"
    # The unique login proves Spring is connected to this fixture database before any HTTP write.
    sql(db, f"""CREATE EXTENSION IF NOT EXISTS pgcrypto;
        WITH actor AS (INSERT INTO users(full_name,email,password_hash)
        VALUES ('Fixture admin','{email}',crypt('{password}',gen_salt('bf'))) RETURNING id)
        INSERT INTO user_roles SELECT actor.id,r.id FROM actor,roles r WHERE r.name='ADMIN';""")
    def login(email):
        return api("POST", "/auth/login", body={"email": email, "password": password})[1]["accessToken"]
    admin = login(email)
    base = "/api/v1/warehouses"
    def account(label, roles):
        address = f"{label}-{run}@phase30a.test"
        _, user = api("POST", "/api/v1/users", admin, {"fullName": label, "email": address,
                      "password": password, "roles": roles}, (200, 201))
        return user["id"], login(address)
    managers = [account("manager" + str(i), ["WAREHOUSE"]) for i in range(3)]
    staff = [account("staff" + str(i), ["WAREHOUSE"]) for i in range(2)]
    sites = []
    primaries = []
    members = []
    for i in range(2):
        _, site = api("POST", base, admin, {"code": f"{run}-{i}", "name": f"Site {i}", "address": "Fixture"}, (201,))
        sites.append(site["id"])
        sitepath = base + "/" + site["id"]
        status = {"active": True, "reason": "Fixture activation"}
        api("PUT", sitepath + "/operational-status", admin, status, (409,))
        _, terms = api("PUT", sitepath + "/primary-manager", admin,
                       {"userId": managers[i][0], "reason": "Primary fixture"})
        primaries.append(terms[0]["id"])
        api("PUT", sitepath + "/operational-status", admin, status, (204,))
        _, terms = api("POST", sitepath + "/assignments", admin, {"userId": staff[i][0], "reason": "Staff fixture"})
        members.append(next(t["id"] for t in terms if t["kind"] == "MEMBER"))
    for i in range(2):
        for _, token in (staff[i], managers[i]):
            _, rows = api("GET", base, token)
            assert [row["id"] for row in rows] == [sites[i]]
            api("GET", base + "/" + sites[i] + "/stock", token)
            api("GET", base + "/" + sites[1-i], token, expected=(404,))
            api("GET", base + "/" + sites[1-i] + "/stock", token, expected=(404,))
    from receiving_api import verify_receiving
    verify_receiving(api, sql, db, run, account, admin, sites, staff)
    verify_transfers(db, run, account, admin, sites, staff, managers, members[1])
    first = base + "/" + sites[0]
    api("POST", first + "/assignments/" + members[0] + "/revoke", admin, {"reason": "Fixture revocation"})
    api("GET", first, staff[0][1], expected=(404,))
    assert api("GET", base, staff[0][1])[1] == []
    barrier = threading.Barrier(2)
    def replace(candidate):
        barrier.wait(timeout=5)
        return api("PUT", first + "/primary-manager", admin, {"userId": candidate[0],
                   "expectedAssignmentId": primaries[0], "reason": "Concurrent fixture"}, (200, 409))[0]
    with ThreadPoolExecutor(2) as pool:
        assert sorted(pool.map(replace, managers[1:])) == [200, 409]
    _, history = api("GET", first + "/assignments", admin)
    assert sum(t["kind"] == "PRIMARY_MANAGER" and not t["endsAt"] for t in history) == 1
    assert {row["id"] for row in api("GET", base, managers[0][1])[1]} == set()
    era = next(t["id"] for t in history if t["kind"] == "PRIMARY_MANAGER" and not t["endsAt"])
    api("PUT", first + "/primary-manager", admin,
        {"expectedAssignmentId": era, "userId": managers[0][0], "reason": "Shared manager test"})
    assert {row["id"] for row in api("GET", base, managers[0][1])[1]} == {sites[0]}
    api("PUT", base + "/" + sites[1] + "/primary-manager", admin,
        {"expectedAssignmentId": primaries[1], "userId": managers[0][0], "reason": "Explicit second site"})
    assert {row["id"] for row in api("GET", base, managers[0][1])[1]} == set(sites)
    print("PASS shared manager sees each warehouse only once explicit terms exist")
    browser_login = None
    if "--delivery-browser" in sys.argv:
        def browser_login(label):
            return api("POST", "/auth/login", body={
                "email": f"{label}-{run}@phase30a.test", "password": password})[1]
    verify_delivery(db, run, account, admin, sites, browser_login)
    print("PASS authenticated assignment, activation, peer directory and stock isolation, JWT revocation and concurrent replacement")


def verify_transfers(db, run, account, admin, sites, staff, managers, destination_membership):
    combined_id, combined = account("transfer-combined", ["WAREHOUSE", "FINANCE"])
    _, unrelated = account("transfer-peer", ["WAREHOUSE"])
    unit, category, product = [uuid4() for _ in range(3)]
    sql(db, f"""
        BEGIN;
        INSERT INTO units(id,name,code) VALUES ('{unit}','Pieces','T-{run}');
        INSERT INTO categories(id,name) VALUES ('{category}','Transfer {run}');
        INSERT INTO products(id,name,sku,unit_id,category_id) VALUES
            ('{product}','Transfer product','T-{run}','{unit}','{category}');
        INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at,avg_cost,avg_cost_known)
            VALUES (gen_random_uuid(),'{product}','{sites[0]}',10,now(),5,true);
        COMMIT;
    """)
    base = "/api/v1/inventory/transfers"
    source, destination = staff[0][1], staff[1][1]
    source_primary, destination_primary = managers[0][1], managers[1][1]
    body = {"sourceWarehouseId": sites[0], "destinationWarehouseId": sites[1],
            "items": [{"productId": str(product), "quantity": 2}]}
    transfer = api("POST", base, source, body, (201,))[1]
    detail = f"{base}/{transfer['id']}"
    for actor in (unrelated, combined):
        assert api("GET", base, actor)[1] == []
        api("GET", detail, actor, expected=(404,))
        api("POST", detail + "/dispatch", actor, expected=(404,))
        api("POST", detail + "/receive", actor, expected=(404,))
    for index, site in enumerate(sites):
        api("POST", f"/api/v1/warehouses/{site}/assignments", admin,
            {"userId": combined_id, "reason": f"Explicit transfer participant site {index + 1}"})
    assert transfer["id"] in {row["id"] for row in api("GET", base, combined)[1]}
    assert api("GET", detail, combined)[1]["allowedActions"] == []
    api("POST", detail + "/dispatch", combined, expected=(404,))
    api("POST", detail + "/dispatch", destination_primary, expected=(404,))
    api("POST", detail + "/dispatch", source, expected=(404,))
    api("POST", detail + "/dispatch", admin, expected=(403,))
    api("POST", detail + "/receive", admin, expected=(403,))
    api("POST", detail + "/post", source, expected=(409,))
    assert api("POST", detail + "/dispatch", source_primary)[1]["status"] == "IN_TRANSIT"
    api("POST", detail + "/receive", source_primary, expected=(404,))
    api("POST", detail + "/receive", source, expected=(404,))
    assert api("GET", detail, destination)[1]["allowedActions"] == ["receive"]
    api("POST", f"/api/v1/warehouses/{sites[1]}/assignments/{destination_membership}/revoke", admin,
        {"reason": "Verify current JWT no longer authorizes transfer receipt"})
    api("GET", detail, destination, expected=(404,))
    api("POST", detail + "/receive", destination, expected=(404,))
    assert api("POST", detail + "/receive", destination_primary)[1]["status"] == "POSTED"
    api("POST", detail + "/receive", destination_primary, expected=(409,))
    api("POST", detail + "/dispatch", source_primary, expected=(409,))
    ledger = "/api/v1/inventory/movements?productId=" + str(product)
    for token, site, delta in ((source, sites[0], -2), (destination_primary, sites[1], 2)):
        page = api("GET", ledger, token)[1]
        assert page["totalElements"] == 1
        assert [(row["warehouseId"], row["quantityDelta"]) for row in page["content"]] == [(site, delta)]
    print("PASS reciprocal transfer roles, combined roles, Admin denial, live revocation, ledger scope and replay")


def verify_delivery(db, run, account, admin, sites, browser_login=None):
    coordinator, coordinator_token = account("coordinator", ["DELIVERY_COORDINATOR"])
    driver, driver_token = account("linked-driver", ["DELIVERY"])
    _, peer = account("peer-driver", ["DELIVERY"])
    _, combined = account("combined-delivery", ["DELIVERY", "DELIVERY_COORDINATOR"])
    api("POST", f"/api/v1/warehouses/{sites[0]}/assignments", admin,
        {"userId": coordinator, "reason": "Plan first warehouse only"})
    _, supervisor = account("delivery-supervisor", ["MANAGER"])
    combined_id, combined_manager = account("coordinator-manager", ["DELIVERY_COORDINATOR", "MANAGER"])
    api("POST", f"/api/v1/warehouses/{sites[0]}/assignments", admin,
        {"userId": combined_id, "reason": "Verify combined dispatch safety"})
    customer, vehicle, order, plan, stop, unit, category, product, order_line, shipment = [uuid4() for _ in range(10)]
    sql(db, f"""
        BEGIN;
        INSERT INTO customers(id,name,code) VALUES ('{customer}','Delivery customer','D-{run}');
        INSERT INTO vehicles(id,registration_number,capacity,capacity_unit,volume_capacity_m3)
            VALUES ('{vehicle}','D-{run}',4,'kg',1);
        INSERT INTO units(id,name,code) VALUES ('{unit}','Each','D-{run}');
        INSERT INTO categories(id,name) VALUES ('{category}','Delivery {run}');
        INSERT INTO products(id,name,sku,unit_id,category_id,weight,volume,dispatch_dimensions_verified)
            VALUES ('{product}','Load fixture','D-{run}','{unit}','{category}',2,0.25,true);
        INSERT INTO sales_orders(id,order_number,customer_id,warehouse_id,order_date,status)
            VALUES ('{order}','D-{run}','{customer}','{sites[0]}','2026-12-01','FULFILLED');
        INSERT INTO sales_order_items(id,sales_order_id,product_id,quantity,unit_price,line_total,fulfilled_qty)
            VALUES ('{order_line}','{order}','{product}',2,1,2,2);
        INSERT INTO fulfilments(id,fulfilment_number,sales_order_id,warehouse_id,status)
            VALUES ('{shipment}','D-{run}','{order}','{sites[0]}','POSTED');
        INSERT INTO fulfilment_items(id,fulfilment_id,sales_order_item_id,product_id,quantity,unit_cost,fulfilled_before)
            VALUES (gen_random_uuid(),'{shipment}','{order_line}','{product}',2,1,0);
        INSERT INTO delivery_plans(id,plan_number,planned_date,vehicle_id,driver_user_id,status)
            VALUES ('{plan}','D-{run}',current_date,'{vehicle}','{driver}','ASSIGNED');
        INSERT INTO delivery_stops(id,plan_id,sales_order_id,stop_sequence,address_snapshot)
            VALUES ('{stop}','{plan}','{order}',1,'Verification stop');
        COMMIT;
    """)
    base = "/api/v1/delivery-plans"
    detail = f"{base}/{plan}"
    dispatch = detail + "/dispatch"
    override = {"overrideReason": "Fixture override must have no authority", "capacity": 999, "volumeCapacityM3": 999}
    for token in (admin, supervisor):
        api("POST", dispatch, token, override, (403,))
    original = sql(db, "SELECT value FROM system_settings WHERE key='allow_vehicle_overload_override'")
    assert original in ("true", "false")
    sql(db, "UPDATE system_settings SET value='true' WHERE key='allow_vehicle_overload_override'")
    try:
        # Wait for the fixture transaction to hold the vehicle row while dispatch starts.
        with ThreadPoolExecutor(max_workers=1) as pool:
            tag = "phase30a_weight_" + run
            update = pool.submit(sql, db, f"""
                SET application_name='{tag}';
                BEGIN;
                UPDATE vehicles SET capacity=3 WHERE id='{vehicle}';
                SELECT pg_sleep(3);
                COMMIT;
            """)
            deadline = monotonic() + 5
            while sql(db, f"SELECT count(*) FROM pg_stat_activity WHERE application_name='{tag}' AND wait_event='PgSleep'") != "1":
                assert monotonic() < deadline, "Vehicle update fixture did not acquire its lock"
                sleep(0.05)
            result = api("POST", dispatch, combined_manager, override, (409,))[1]
            assert "weight limit exceeded" in str(result)
            update.result(timeout=5)
        assert sql(db, f"SELECT status FROM delivery_plans WHERE id='{plan}'") == "ASSIGNED"
        assert sql(db, f"SELECT load_volume_m3 IS NULL FROM delivery_stops WHERE id='{stop}'") == "t"
        if browser_login:
            from receiving_browser import verify_capacity_browser
            verify_capacity_browser(browser_login("delivery-supervisor"), browser_login("coordinator-manager"), f"D-{run}")
        sql(db, f"UPDATE vehicles SET capacity=5, volume_capacity_m3=0.6 WHERE id='{vehicle}'")
        assert api("POST", dispatch, coordinator_token)[1]["status"] == "DISPATCHED"
    finally:
        sql(db, f"UPDATE system_settings SET value='{original}' WHERE key='allow_vehicle_overload_override'")
    print("PASS dispatch API roles and ignored bypass fields; concurrent vehicle change; valid two-limit dispatch")
    for token in (peer, combined):
        assert api("GET", base, token)[1] == []
        api("GET", detail, token, expected=(404,))
        api("PATCH", detail + f"/stops/{stop}", token, {"result": "DELIVERED"}, (404,))
    assert [row["id"] for row in api("GET", base, coordinator_token)[1]] == [str(plan)]
    assert [row["id"] for row in api("GET", base, driver_token)[1]] == [str(plan)]
    api("PATCH", detail + f"/stops/{stop}", coordinator_token, {"result": "DELIVERED"}, (403,))
    api("POST", detail + "/complete", driver_token, expected=(403,))
    api("PATCH", detail + f"/stops/{stop}", driver_token, {"result": "DELIVERED", "proofReference": "FIXTURE"})
    api("POST", detail + "/complete", coordinator_token)
    print("PASS scoped coordinator, assigned driver, peer and combined-role delivery boundaries")


if __name__ == "__main__":
    main()
