"""Run B3 against disposable loopback PostgreSQL and scoped synthetic accounts."""
import os
import secrets
import subprocess
from concurrent.futures import ThreadPoolExecutor
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from uuid import uuid4
from zipfile import ZipFile

import transfer_smoke as support

ROOT = support.ROOT
support.DB = "phase30b_b3_smoke"
support.ROLE = "phase30b_b3"
support.DB_PORT = 55473
support.http.ORIGIN = "http://127.0.0.1:18863"
support.browser_tools.UI = "http://127.0.0.1:15863"
CHROME = "http://127.0.0.1:19863"
support.CHROME = CHROME
support.TARGET_VERSION = 36
API = "/api/v1"


def now():
    return datetime.now(timezone.utc)


def fixture(db):
    sql = lambda statement: support.sql(db, statement)
    assert sql("SELECT current_database(),current_user,(SELECT max(version::int) FROM flyway_schema_history WHERE success)") == f"{support.DB}|{support.ROLE}|36"
    sql("CREATE EXTENSION IF NOT EXISTS pgcrypto")
    accounts = {}
    password = secrets.token_urlsafe(24)
    roles = {"warehouse": ["WAREHOUSE"], "primary": ["WAREHOUSE"], "purchasing": ["PURCHASING"],
             "manager": ["MANAGER"], "finance": ["FINANCE"], "peer": ["WAREHOUSE", "FINANCE"]}
    for name, grants in roles.items():
        actor = str(uuid4())
        email = name + "@phase30b-b3.test"
        values = ",".join(f"'{role}'" for role in grants)
        sql(f"""INSERT INTO users(id,full_name,email,password_hash) VALUES
                  ('{actor}','B3 {name}','{email}',crypt('{password}',gen_salt('bf')));
              INSERT INTO user_roles SELECT '{actor}',id FROM roles WHERE name IN ({values});""")
        session = support.http.api("POST", "/auth/login", body={"email": email, "password": password})[1]
        accounts[name] = (actor, session)

    site, other, supplier, category, unit, product, rejected_product, concurrent_product = [str(uuid4()) for _ in range(8)]
    primary, warehouse, purchasing, peer = [accounts[n][0] for n in ("primary", "warehouse", "purchasing", "peer")]
    sql(f"""
        BEGIN;
        INSERT INTO warehouses(id,code,name,address,active,created_at,updated_at) VALUES
            ('{site}','B3MAIN','B3 main','Fixture',true,now(),now()),
            ('{other}','B3PEER','B3 peer','Fixture',true,now(),now());
        INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason) VALUES
            ('{site}','{primary}','PRIMARY_MANAGER','{primary}','B3 fixture'),
            ('{site}','{warehouse}','MEMBER','{primary}','B3 fixture'),
            ('{site}','{purchasing}','MEMBER','{primary}','B3 fixture'),
            ('{other}','{peer}','PRIMARY_MANAGER','{primary}','B3 fixture');
        UPDATE warehouses SET operational_active=true WHERE id IN ('{site}','{other}');
        INSERT INTO categories(id,name) VALUES ('{category}','B3 fixtures');
        INSERT INTO units(id,code,name,allows_decimal) VALUES ('{unit}','B3EA','B3 each',false);
        INSERT INTO products(id,sku,name,category_id,unit_id) VALUES
          ('{product}','B3A','B3 original value','{category}','{unit}'),
          ('{rejected_product}','B3R','B3 rejected goods','{category}','{unit}'),
          ('{concurrent_product}','B3C','B3 concurrent corrections','{category}','{unit}');
        INSERT INTO suppliers(id,name,active) VALUES ('{supplier}','B3 supplier',true);
        COMMIT;
        """)
    return accounts, site, other, supplier, product, rejected_product, concurrent_product


def verify(db, artifact, browser_enabled=False, restart=None):
    accounts, site, other, supplier, product, rejected_product, concurrent_product = fixture(db)
    sql = lambda statement: support.sql(db, statement)

    def call(method, path, who, body=None, expected=(200,)):
        return support.http.api(method, API + path, accounts[who][1]["accessToken"], body, expected)[1]

    def draft(product_id, quantity, cost):
        return call("POST", "/purchase-orders", "purchasing", {"supplierId": supplier,
                    "orderDate": date.today().isoformat(), "items": [{"productId": product_id,
                        "quantity": quantity, "unitCost": cost}]}, (201,))

    def approve_po(po, allocations=None, default=None):
        endpoint = "/purchase-orders/" + po["id"]
        call("POST", endpoint + "/receiving-plans", "purchasing", {"defaultWarehouseId": (default or site) if allocations is None else None,
             "allocations": allocations or [], "reason": "B3 authorized destination"}, (201,))
        call("POST", endpoint + "/submit", "purchasing")
        call("POST", endpoint + "/approve", "manager")

    def receive(po, quantity, accepted, expected=(201,), destination=None, actor="warehouse"):
        receipt = call("POST", "/goods-receipts", actor, {"purchaseOrderId": po["id"], "warehouseId": destination or site,
             "receivedDate": date.today().isoformat(), "items": [{"purchaseOrderItemId": po["items"][0]["id"],
                "receivedQuantity": quantity, "acceptedQuantity": accepted, "rejectionLocation": "QA holding bay",
                "rejectionEvidence": "Fixture observation"}]}, expected)
        if expected == (201,):
            return call("POST", "/goods-receipts/" + receipt["id"] + "/post", actor)
        return receipt

    def correction(receipt, accepted, rejected=0, **extra):
        return {"operationKey": str(uuid4()), "receiptItemId": receipt["items"][0]["id"],
                "financeReviewerId": accounts["finance"][0], "accepted": accepted, "rejected": rejected,
                "reason": "Incorrect receipt data", "sourceReference": "Isolated receiving evidence"} | extra

    at=now()
    evidence = {"obligation": "CLEAR", "supplierReference": "Synthetic supplier confirmation",
                "periodReference": "Synthetic open period", "sourcePeriodEligible": True,
                "periodStart": (at-timedelta(days=1)).isoformat(), "periodEnd": (at+timedelta(days=1)).isoformat(),
                "expiresAt": (at+timedelta(hours=1)).isoformat(), "valueApproved": True}

    def commands(c):
        return f"/goods-receipts/{c['receiptId']}/corrections/{c['id']}/commands"

    def act(c, name, who, expected=(200,), **payload):
        if name=="REVIEW_FINANCE" and payload.get("financeEvidence") is not None:
            identity=sql(f"SELECT purchase_order_id,received_date FROM goods_receipts WHERE id='{c['receiptId']}'").split("|")
            scope={"supplierId":supplier,"purchaseOrderId":identity[0],"receivedDate":identity[1],
                  "receiptItemId":c["receiptItemId"],"warehouseId":c["warehouseId"],
                  "accepted":c["approvedAcceptedCorrection"],"rejected":c["approvedRejectedCorrection"],"currency":"EGP"}
            payload["financeEvidence"]={"scope":scope} | payload["financeEvidence"]
        return call("POST", commands(c), who, {"operationKey": str(uuid4()), "action": name,
                     "expectedRevision": c["revision"]} | payload, expected)

    def propose(receipt, accepted, rejected=0):
        return call("POST", "/goods-receipts/" + receipt["id"] + "/corrections", "warehouse",
                    correction(receipt, accepted, rejected))

    def reviewed(c):
        c = act(c,"VERIFY_SITE","primary",note="Quantity, unit and provenance independently confirmed")
        return act(c,"REVIEW_FINANCE","finance",financeEvidence=evidence)

    def verify_partial_split():
        sql(f"""INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
          VALUES ('{other}','{accounts['purchasing'][0]}','MEMBER','{accounts['primary'][0]}','B3 split fixture')""")
        partial=draft(product,100,10)
        target=f"/purchase-orders/{partial['id']}"
        line=partial["items"][0]["id"]
        call("POST",target+"/receiving-plans","purchasing",{"allocations":[
            {"lineId":line,"warehouseId":site,"quantity":60},
            {"lineId":line,"warehouseId":other,"quantity":40}],"reason":"Evidence for two destinations"},(201,))
        call("POST",target+"/submit","purchasing")
        call("POST",target+"/approve","manager")
        source=receive(partial,50,50)
        c=reviewed(propose(source,10))
        post={"operationKey":str(uuid4()),"action":"POST","expectedRevision":1}
        assert call("POST",commands(c),"warehouse",post)["state"]=="POSTED"
        purchase=call("GET",target,"purchasing")["items"][0]["receiptTotals"]
        assert (purchase["grossPhysical"],purchase["netAccepted"],purchase["commercialOutstanding"],purchase["receivingAuthority"])==(50,40,60,50)
        assert call("GET",target+"/receiving-balances","warehouse")==[{"lineId":line,"warehouseId":site,"remaining":10}]
        assert call("GET",target+"/receiving-balances","peer")==[{"lineId":line,"warehouseId":other,"remaining":40}]
        warehouse_totals=call("GET",target,"warehouse")["items"][0]["receiptTotals"]
        assert warehouse_totals["commercialOutstanding"] is None and warehouse_totals["receivingAuthority"]==10
        receive(partial,11,11,(409,))
        history=call("GET",target+"/receiving-plans","purchasing")
        call("POST",target+"/receiving-plans","purchasing",{"expectedRevision":history[0]["id"],"defaultWarehouseId":site,
              "allocations":[],"reason":"Obsolete plan path cannot restore corrected authority"},(409,))
        sql(f"""UPDATE warehouse_assignments SET ends_at=clock_timestamp(),ended_by='{accounts['primary'][0]}',
                 end_reason='Synthetic assignment revocation' WHERE warehouse_id='{site}' AND user_id='{accounts['warehouse'][0]}'""")
        call("POST",commands(c),"warehouse",post,(404,))
        call("GET",f"/goods-receipts/{source['id']}/corrections","warehouse",None,(404,))
        print("PASS active A60/B40 split: A remains 10, B remains 40, commercial shortfall is 60; assignment revocation denies history and replay")

    if os.environ.get("B3_ALLOC_ONLY")=="1":
        verify_partial_split()
        return

    if os.environ.get("B4_INTEGRATED")=="1":
        from b4_integration import run
        run(sql,call,accounts,site,other,product,draft,approve_po,receive,propose,reviewed,act,evidence,restart,browser_enabled)
        return

    first=draft(product,100,10)
    approve_po(first)
    receive(first,100,100)
    po=draft(product,100,14)
    approve_po(po)
    receipt=receive(po,100,100)
    orig=correction(receipt,20)
    path="/goods-receipts/"+receipt["id"]+"/corrections"
    case=call("POST",path,"warehouse",orig)
    assert call("POST",path,"warehouse",orig)["id"]==case["id"]
    call("POST",path,"warehouse",orig | {"accepted":21},(409,))
    act(case,"VERIFY_SITE","warehouse",(404,),note="self approval denied")
    act(case,"VERIFY_SITE","peer",(404,),note="cross-site request denied")
    case=act(case,"VERIFY_SITE","primary",note="Exact source quantity and unit verified")
    act(case,"REVIEW_FINANCE","peer",(404,),financeEvidence=evidence)
    assert act(case,"REVIEW_FINANCE","finance",financeEvidence=evidence | {"obligation":"UNKNOWN"})["state"]=="FINANCE_HOLD"
    assert act(case,"REVIEW_FINANCE","finance",financeEvidence=evidence | {"sourcePeriodEligible":False})["state"]=="FINANCE_HOLD"
    assert act(case,"REVIEW_FINANCE","finance",financeEvidence=evidence | {"expiresAt":(at-timedelta(seconds=1)).isoformat()})["state"]=="FINANCE_HOLD"
    assert act(case,"REVIEW_FINANCE","finance",financeEvidence=evidence | {"scope":None})["holdReason"]=="FINANCE_EVIDENCE_SCOPE_MISMATCH"
    assert act(case,"REVIEW_FINANCE","finance",financeEvidence=evidence | {"scope":{"warehouseId":other}})["holdReason"]=="FINANCE_EVIDENCE_SCOPE_MISMATCH"
    assert act(case,"REVIEW_FINANCE","finance",financeEvidence=evidence | {"obligation":"MATCHED"})["state"]=="FINANCE_HOLD"
    assert act(case,"REVIEW_FINANCE","finance",financeEvidence=evidence | {"obligation":"DISPUTED"})["state"]=="FINANCE_HOLD"
    case=act(case,"REVIEW_FINANCE","finance",financeEvidence=evidence)
    assert case["state"]=="APPROVED"
    cmd={"operationKey":str(uuid4()),"action":"POST","expectedRevision":1}
    assert call("POST",commands(case),"warehouse",cmd)["state"]=="POSTED"
    assert call("POST",commands(case),"warehouse",cmd)["state"]=="POSTED"
    call("POST",commands(case),"warehouse",cmd | {"note":"Changed posting payload"},(409,))
    assert sql(f"SELECT quantity,known_value FROM stock_balances WHERE product_id='{product}' AND warehouse_id='{site}'")=="180.000|2120.000000"
    assert sql(f"SELECT o.quantity_delta,o.carrying_value_delta,base.carrying_value_delta FROM inventory_operations o JOIN inventory_operations base ON base.id=o.compensates_id WHERE o.source_id='{case['id']}'")=="-20.000|-280.000000|1400.000000"
    details=call("GET","/purchase-orders/"+po["id"],"purchasing")
    totals=details["items"][0]["receiptTotals"]
    assert (totals["grossPhysical"],totals["netAccepted"],totals["receivingAuthority"],totals["commercialOutstanding"]) == (100,80,0,20), totals
    receive(po,1,1,(409,))
    po_path="/purchase-orders/"+po["id"]
    plans=call("GET",po_path+"/receiving-plans","purchasing")
    plan=call("POST",po_path+"/receiving-reconciliation","purchasing",{"action":"REALLOCATE","commitmentEvidence":"Supplier confirms surviving order",
         "plan":{"expectedRevision":plans[0]["id"],"defaultWarehouseId":site,"reason":"Restore exact approved receiving authority","allocations":[]}},(201,))
    call("POST",po_path+f"/receiving-plans/{plan}/approve","manager",None,(204,))
    assert call("GET",po_path+"/receiving-balances","warehouse")[0]["remaining"]==20
    assert call("GET",po_path+"/receiving-balances","peer")==[]
    if os.environ.get("B4_CONTRACT"):
        baseline=os.environ["B4_CONTRACT"]=="baseline"
        count=lambda order: call("GET","/purchase-orders/"+order["id"],"purchasing")["items"][0]["receiptTotals"]
        detail=call("GET","/goods-receipts/"+receipt["id"],"manager")["items"][0]
        assert detail["remainingAfterThisReceipt"]==(0 if baseline else 20),detail
        root=draft(rejected_product,5,9)
        approve_po(root)
        rejected=receive(root,5,0)
        def replace(order, source, quantity, approve=True):
            target=draft(rejected_product,quantity,0)
            link={"replacementLine":target["items"][0]["id"],"originalLine":order["items"][0]["id"],
                  "rejectedReceiptLine":source["items"][0]["id"],"arrangement":"FREE",
                  "financeReviewer":accounts["finance"][0],"commercialEvidence":"B4 verified existing commitment"}
            path="/purchase-orders/"+target["id"]+"/replacement-links"
            call("POST",path,"purchasing",link)
            if not baseline:
                call("POST",path,"purchasing",link)
                call("POST",path,"purchasing",link | {"commercialEvidence":"Changed evidence"},(409,))
            call("POST","/replacement-reviews/"+link["replacementLine"],"finance",{"costEvidence":"Verified zero","valuationUnitCost":0})
            if approve: approve_po(target)
            return target
        replacement=replace(root,rejected,5)
        partial=receive(replacement,3,2)
        call("POST","/purchase-orders/"+replacement["id"]+"/cancel","manager")
        totals=count(root)
        assert (totals["freeReplacementCoverage"],totals["commercialOutstanding"])==((5 if baseline else 2),3),totals
        if not baseline:
            adjusted=reviewed(propose(partial,1))
            assert act(adjusted,"POST","warehouse")["state"]=="POSTED"
            totals=count(root)
            assert (totals["freeReplacementCoverage"],totals["commercialOutstanding"])==(1,4),totals
            onward=replace(replacement,partial,1)
            receive(onward,1,1)
            totals=count(root)
            assert (totals["freeReplacementCoverage"],totals["commercialOutstanding"])==(2,3),totals
            claims=[replace(root,rejected,3,approve=False) for _ in range(2)]
            for claim in claims:
                call("POST",f"/purchase-orders/{claim['id']}/receiving-plans","purchasing",
                     {"defaultWarehouseId":site,"allocations":[],"reason":"Competing replacement claim"},(201,))
            with ThreadPoolExecutor(max_workers=2) as workers:
                verdicts=list(workers.map(lambda order: support.http.api("POST",API+f"/purchase-orders/{order['id']}/submit",
                    accounts["purchasing"][1]["accessToken"],None,(200,409))[0],claims))
            assert sorted(verdicts)==[200,409],verdicts
            remainder=claims[verdicts.index(200)]
            call("POST",f"/purchase-orders/{remainder['id']}/approve","manager")
            receive(remainder,3,3)
            assert count(root)["commercialOutstanding"]==0
        print("BASELINE reproduced receipt 0 versus quota 20 and ended replacement coverage 5 versus fulfilled 2" if baseline else "PASS B4 receipt authority and short-closed/onward replacement contracts")
        return

    later_po=draft(product,1,14)
    approve_po(later_po)
    receive(later_po,1,1)
    dependency=reviewed(propose(receipt,1))
    dependency=act(dependency,"POST","warehouse")
    assert dependency["holdReason"]=="DEPENDENT_OR_RESERVED_INVENTORY"
    renewed=act(dependency,"RESUBMIT","warehouse",note="Request independent reinvestigation")
    assert renewed["revision"]==2 and renewed["state"]=="SUBMITTED"
    act(dependency,"VERIFY_SITE","primary",(409,),note="Stale revision cannot be approved")
    print("PASS original cost compensation: 200 / 2400 EGP to 180 / 2120 EGP, scope, evidence, replay, approval and controlled reopening")

    rejected_po=draft(rejected_product,20,9)
    approve_po(rejected_po)
    rejected_receipt=receive(rejected_po,20,0)
    rejected_case=reviewed(propose(rejected_receipt,0,5))
    assert act(rejected_case,"POST","warehouse")["state"]=="POSTED"
    assert sql(f"SELECT count(*) FROM stock_movements WHERE product_id='{rejected_product}'")=="0"
    reject_path=f"/goods-receipts/{rejected_receipt['id']}/rejected-custody"
    custody=call("GET",reject_path,"primary")[0]
    assert custody["remaining"]==15
    call("POST",reject_path+f"/{custody['receiptItemId']}/handover","primary",{"quantity":2,"evidence":"Confirmed physical supplier pickup","operationKey":str(uuid4())})
    assert call("GET",reject_path,"warehouse")[0]["remaining"]==13
    rq=call("GET","/purchase-orders/"+rejected_po["id"],"purchasing")["items"][0]["receiptTotals"]
    assert (rq["grossRejected"],rq["netPhysical"],rq["netAccepted"],rq["receivingAuthority"])==(20,15,0,0), rq

    new_po=draft(rejected_product,15,0)
    replacement={"replacementLine":new_po["items"][0]["id"],"originalLine":rejected_po["items"][0]["id"],
        "rejectedReceiptLine":rejected_receipt["items"][0]["id"],"arrangement":"FREE","financeReviewer":accounts["finance"][0],
        "commercialEvidence":"Verified free original-order fulfilment"}
    reviewers=call("GET","/purchase-orders/"+new_po["id"]+"/replacement-reviewers","purchasing")
    assert accounts["finance"][0] in {reviewer["id"] for reviewer in reviewers}
    call("GET","/purchase-orders/"+new_po["id"]+"/replacement-reviewers","warehouse",None,(403,))
    call("POST","/purchase-orders/"+new_po["id"]+"/replacement-links","purchasing",replacement)
    finance_links=call("GET","/replacement-reviews","finance")
    assert finance_links[0]["commercialEvidence"]==replacement["commercialEvidence"]
    assert call("GET","/replacement-reviews","peer")==[]
    call("POST","/replacement-reviews/"+replacement["replacementLine"],"finance",{"costEvidence":"Verified separately documented zero", "valuationUnitCost":0})
    approve_po(new_po)
    extra=draft(rejected_product,1,0)
    call("POST","/purchase-orders/"+extra["id"]+"/replacement-links","purchasing",
         replacement | {"replacementLine":extra["items"][0]["id"]},(409,))
    new_receipt=receive(new_po,15,15)
    assert sql(f"SELECT carrying_value_delta FROM inventory_operations WHERE source_id='{new_receipt['id']}'")=="0.000000"
    totals=call("GET","/purchase-orders/"+rejected_po["id"],"purchasing")["items"][0]["receiptTotals"]
    assert (totals["netAccepted"],totals["freeReplacementCoverage"],totals["commercialOutstanding"])==(0,15,5),totals
    print("PASS rejected-only correction, custody handover, zero sellable correction, and free replacement obligation counted once")

    concurrent_po=draft(concurrent_product,100,10)
    approve_po(concurrent_po)
    concurrent_receipt=receive(concurrent_po,100,100)
    cases=[reviewed(propose(concurrent_receipt,70)) for _ in range(2)]
    with ThreadPoolExecutor(max_workers=2) as workers:
        outcomes=list(workers.map(lambda c: act(c,"POST","warehouse")["state"],cases))
    assert sorted(outcomes)==["FINANCE_HOLD","POSTED"], outcomes
    assert sql(f"SELECT quantity,known_value FROM stock_balances WHERE product_id='{concurrent_product}'") == "30.000|300.000000"
    print("PASS concurrent corrections preserve the approved original cap and carrying value")

    rollback=reviewed(propose(concurrent_receipt,1))
    rollback_command={"operationKey":str(uuid4()),"action":"POST","expectedRevision":1}
    sql(f"""CREATE FUNCTION b3_fixture_interrupt_compensation() RETURNS trigger LANGUAGE plpgsql AS $$
        BEGIN IF NEW.correction_id='{rollback['id']}' THEN RAISE EXCEPTION 'requested fixture rollback'; END IF;
        RETURN NEW; END $$;
        CREATE TRIGGER b3_fixture_interrupt BEFORE INSERT ON receipt_compensations FOR EACH ROW
        EXECUTE FUNCTION b3_fixture_interrupt_compensation();""")
    call("POST",commands(rollback),"warehouse",rollback_command,(500,))
    assert sql(f"SELECT count(*) FROM inventory_operations WHERE source_id='{rollback['id']}'")=="0"
    assert sql(f"SELECT quantity,known_value FROM stock_balances WHERE product_id='{concurrent_product}'")=="30.000|300.000000"
    assert sql(f"SELECT count(*) FROM receipt_correction_events WHERE id='{rollback_command['operationKey']}'")=="0"
    sql("DROP TRIGGER b3_fixture_interrupt ON receipt_compensations; DROP FUNCTION b3_fixture_interrupt_compensation();")
    assert call("POST",commands(rollback),"warehouse",rollback_command)["state"]=="POSTED"
    print("PASS atomic rollback after stock posting and retry with the same command key")

    short_po=draft(product,100,14)
    approve_po(short_po)
    short_receipt=receive(short_po,40,40)
    short_path="/purchase-orders/"+short_po["id"]
    assert call("POST",short_path+"/cancel","manager")["status"]=="CLOSED"
    short_case=reviewed(propose(short_receipt,10))
    assert act(short_case,"POST","warehouse")["state"]=="POSTED"
    before_close=call("GET",short_path,"purchasing")["items"][0]["receiptTotals"]
    assert (before_close["netAccepted"],before_close["commercialOutstanding"],before_close["receivingAuthority"])==(30,70,0)
    previous=call("GET",short_path+"/receiving-plans","purchasing")[0]["id"]
    close=call("POST",short_path+"/receiving-reconciliation","purchasing",{"action":"CLOSE","commitmentEvidence":"Supplier confirms remainder ended",
        "plan":{"expectedRevision":previous,"reason":"Document ended supplier commitment","allocations":[]}},(201,))
    next_short=reviewed(propose(short_receipt,1))
    assert act(next_short,"POST","warehouse")["state"]=="POSTED"
    call("POST",short_path+f"/receiving-plans/{close}/approve","manager",None,(409,))
    close=call("POST",short_path+"/receiving-reconciliation","purchasing",{"action":"CLOSE","commitmentEvidence":"Supplier confirms fresh remainder ended",
        "plan":{"expectedRevision":close,"reason":"Reconcile the new receipt evidence","allocations":[]}},(201,))
    call("POST",short_path+f"/receiving-plans/{close}/approve","manager",None,(204,))
    assert call("GET",short_path,"purchasing")["items"][0]["receiptTotals"]["commercialOutstanding"]==0

    cancelled=draft(rejected_product,5,9)
    call("POST","/purchase-orders/"+cancelled["id"]+"/cancel","purchasing")
    paid=draft(rejected_product,5,12)
    paid_link={"replacementLine":paid["items"][0]["id"],"originalLine":cancelled["items"][0]["id"],
               "arrangement":"PAID","financeReviewer":accounts["finance"][0],"commercialEvidence":"Evidenced new supplier commitment"}
    call("POST","/purchase-orders/"+paid["id"]+"/replacement-links","purchasing",paid_link)
    call("POST","/replacement-reviews/"+paid_link["replacementLine"],"finance",{"costEvidence":"Agreed paid cost","valuationUnitCost":12})
    approve_po(paid)
    assert call("GET","/purchase-orders/"+paid["id"],"purchasing")["items"][0]["receiptTotals"]["commercialOutstanding"]==5
    assert call("GET","/purchase-orders/"+cancelled["id"],"purchasing")["status"]=="CANCELLED"
    print("PASS independently closed short remainder and separately approved paid replacement for a cancelled commitment")

    mixed_po=draft(product,10,2)
    approve_po(mixed_po)
    mixed_receipt=receive(mixed_po,10,9)
    mixed=reviewed(propose(mixed_receipt,1,1))
    assert act(mixed,"POST","warehouse")["state"]=="POSTED"
    mixed_totals=call("GET","/purchase-orders/"+mixed_po["id"],"purchasing")["items"][0]["receiptTotals"]
    assert (mixed_totals["netPhysical"],mixed_totals["netAccepted"],mixed_totals["receivingAuthority"])==(8,8,0),mixed_totals
    assert sql(f"SELECT carrying_value_delta FROM inventory_operations WHERE source_id='{mixed['id']}'")=="-2.000000"
    print("PASS mixed rejected and accepted compensation, stale approval and changed command protection")

    if browser_enabled:
        with support.urlopen(CHROME + "/json/list",timeout=6) as response:
            import json
            page=next(row for row in json.load(response) if row["type"]=="page")
        browser=support.Browser.__new__(support.Browser)
        browser.socket=support.create_connection(page["webSocketDebuggerUrl"],timeout=10,suppress_origin=True)
        browser.sequence=0
        try:
            browser.go("/login")
            browser.actor(accounts["warehouse"][1],"/goods-receipts")
            browser.button("Corrections and custody", "tbody tr", rejected_receipt["receiptNumber"])
            browser.expect("document.querySelector('dialog[open]')?.textContent.includes('13 of 20 rejected units')", "Custody remainder")
            browser.actor(accounts["finance"][1],"/purchase-orders")
            browser.button("Procurement reviews")
            browser.expect("document.querySelector('dialog[open]')?.textContent.includes('B3 original value')", "Nominated Finance case")
            browser.actor(accounts["warehouse"][1],"/goods-receipts")
            browser.button("Corrections and custody", "tbody tr", concurrent_receipt["receiptNumber"])
            for name,value in {"receiptItemId":concurrent_receipt["items"][0]["id"],"accepted":"1",
                    "financeReviewerId":accounts["finance"][0],"sourceReference":"Browser verification evidence",
                    "reason":"Browser entry error"}.items():
                browser.field(f'[name="{name}"]',value)
            browser.button("Submit correction","dialog[open]")
            browser.expect(browser.has("Submitted for independent verification.","dialog[open]"),"Browser submitted case")

            def open_case():
                target="[...document.querySelectorAll('dialog[open] details')].find(d=>d.textContent.includes('Browser entry error'))"
                browser.expect(f"Boolean({target})","Browser case visible to authorized actor")
                browser.js(f"{target}.open=true")

            browser.actor(accounts["primary"][1],"/goods-receipts")
            browser.button("Corrections and custody","tbody tr",concurrent_receipt["receiptNumber"])
            open_case()
            browser.button("Verify source evidence","dialog[open] details[open]","Browser entry error")
            browser.field('[name="note"]',"Browser independently verified original evidence and unit")
            browser.button("Record decision","dialog[open]")
            browser.expect(browser.has("Review action recorded.","dialog[open]"),"Browser site verification")
            browser.actor(accounts["finance"][1],"/purchase-orders")
            browser.button("Procurement reviews")
            open_case()
            browser.button("Review financial evidence","dialog[open] details[open]","Browser entry error")
            browser.button("Record decision","dialog[open]")
            browser.expect(browser.has("Financial hold","dialog[open]"),"Browser Finance hold")
            open_case()
            browser.button("Review financial evidence","dialog[open] details[open]","Browser entry error")
            def local(when): return when.astimezone().strftime("%Y-%m-%dT%H:%M")
            for name,value in {"obligation":"CLEAR","supplierReference":"Browser supplier confirmation",
                    "periodReference":"Browser period evidence", "periodStart":local(now()-timedelta(days=1)),
                    "periodEnd":local(now()+timedelta(days=1)),"expiresAt":local(now()+timedelta(hours=1))}.items():
                browser.field(f'[name="{name}"]',value)
            browser.js("document.querySelector('[name=scopeConfirmed]').click(); document.querySelector('[name=sourcePeriodEligible]').click(); document.querySelector('[name=valueApproved]').click();")
            browser.button("Record decision","dialog[open]")
            browser.expect(browser.has("Review action recorded.","dialog[open]"),"Browser Finance approval")
            browser.actor(accounts["warehouse"][1],"/goods-receipts")
            browser.button("Corrections and custody","tbody tr",concurrent_receipt["receiptNumber"])
            open_case()
            browser.button("Post correction","dialog[open] details[open]","Browser entry error")
            browser.button("Confirm correction","dialog[open]")
            browser.expect(browser.has("Review action recorded.","dialog[open]"),"Browser posted case")
            assert sql(f"SELECT quantity,known_value FROM stock_balances WHERE product_id='{concurrent_product}'")=="28.000|280.000000"
            browser.call("Emulation.setDeviceMetricsOverride",width=480,height=850,deviceScaleFactor=1,mobile=False)
            browser.expect("document.querySelector('dialog[open]').getBoundingClientRect().width<=innerWidth", "Mobile dialog fits viewport")
            browser.js("document.querySelector('dialog[open] select').focus()")
            for kind in ("keyDown","keyUp"):
                browser.call("Input.dispatchKeyEvent",type=kind,key="Tab",code="Tab",windowsVirtualKeyCode=9)
            browser.expect("document.querySelector('dialog[open]').contains(document.activeElement)","Keyboard focus remains in the dialog")
            browser.call("Emulation.clearDeviceMetricsOverride")
            from base64 import b64decode
            (artifact/"correction-history.png").write_bytes(b64decode(browser.call("Page.captureScreenshot",format="png")["data"]))
            print("PASS browser: warehouse request, distinct site verification, Finance hold and approval, compensation, and history")
        finally:
            browser.socket.close()
    sql(f"DELETE FROM user_roles WHERE user_id='{accounts['warehouse'][0]}'")
    call("POST",commands(case),"warehouse",cmd,(403,))
    print("PASS revoked warehouse actor cannot replay a recorded result")


def main():
    jar=Path(os.environ["B3_TEST_JAR"]).resolve(strict=True) if os.environ.get("B3_TEST_JAR") else ROOT/"Backend/target/distribumind-backend-0.1.0.jar"
    migration="V36__receipt_compensation_and_procurement_reconciliation.sql"
    with ZipFile(jar) as package:
        assert package.read("BOOT-INF/classes/db/migration/"+migration)==(ROOT/"Backend/src/main/resources/db/migration"/migration).read_bytes()
    native=Path(os.environ["B3_NATIVE_PG_BIN"]).resolve(strict=True)
    client=Path(os.environ["B3_NATIVE_PG_CLIENT_BIN"]).resolve(strict=True)
    use_browser=os.environ.get("B3_BROWSER")=="1"
    artifact=ROOT/"artifacts"/os.environ.get("B3_ARTIFACT_PHASE","phase30b-b3")/("smoke-"+uuid4().hex[:10])
    artifact.mkdir(parents=True)
    processes=[]
    environment=os.environ | {"VITE_API_BASE_URL":support.http.ORIGIN}

    def start(label,args,cwd,env):
        with (artifact/(label+".log")).open("wb") as log:
            child=subprocess.Popen(args,cwd=cwd,env=env,stdout=log,stderr=subprocess.STDOUT,creationflags=support.WINDOW)
        processes.append(child)
        return child

    import socket
    for port in (55473,18863,15863,19863):
        with socket.socket() as listener:
            listener.bind(("127.0.0.1",port))
    data, postgres=support.native_cluster(native,client,artifact)
    try:
        config=environment | {"DB_URL":f"jdbc:postgresql://127.0.0.1:{support.DB_PORT}/{support.DB}",
            "DB_USERNAME":support.ROLE,"DB_PASSWORD":secrets.token_hex(24),"SERVER_PORT":"18863",
            "CORS_ALLOWED_ORIGINS":support.browser_tools.UI,"JWT_SECRET":secrets.token_hex(48),"AI_SERVICE_TOKEN":""}
        config["INVENTORY_OPENING_ENABLED"] = "true" if os.environ.get("B4_INTEGRATED")=="1" else "false"
        backend=None
        def restart(mode):
            nonlocal backend
            if backend is not None and backend.poll() is None:
                backend.terminate()
                backend.wait(timeout=15)
            options=["--spring.profiles.active=write-hold","--app.maintenance.prune-initial-delay-ms=500"] if mode=="write-hold" else []
            backend=start("backend-"+mode,[support.JAVA,"-jar",str(jar),"--server.address=127.0.0.1",*options],ROOT,config)
            support.wait_http(support.http.ORIGIN+"/actuator/health",backend,"Backend")
        restart("normal")
        if use_browser:
            vite=ROOT/"Frontend/node_modules/vite/bin/vite.js"
            build=start("frontend-build",[support.NODE,str(vite),"build","--outDir",str(artifact/"ui")],ROOT/"Frontend",environment)
            assert build.wait(timeout=75)==0
            ui=start("frontend",[support.NODE,str(vite),"preview","--outDir",str(artifact/"ui"),"--host","127.0.0.1","--port","15863","--strictPort"],ROOT/"Frontend",environment)
            support.wait_http(support.browser_tools.UI+"/login",ui,"Frontend")
            chrome=start("chrome",[str(support.CHROME_EXE),"--headless=new","--disable-gpu","--no-first-run","--remote-debugging-port=19863","--user-data-dir="+str(artifact/"chrome"),"about:blank"],ROOT,environment)
            support.wait_http(CHROME+"/json/list",chrome,"Chrome")
        verify(client,artifact,use_browser,restart)
        if use_browser:
            support.smoke(client,artifact,"b3-regression")
    finally:
        for child in reversed(processes):
            if child.poll() is None:
                child.terminate()
                child.wait(timeout=15)
        support.native_command(native,"pg_ctl","stop","-D",str(data),"-m","fast","-w","-t","20")
        postgres.wait(timeout=10)
        print("Evidence:",artifact)


if __name__=="__main__":
    main()
