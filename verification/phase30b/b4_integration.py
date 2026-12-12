"""Combined B4 procurement, valuation, custody and packaged recovery scenario."""
from concurrent.futures import ThreadPoolExecutor
import os
from datetime import datetime, timedelta, timezone
from decimal import Decimal
from time import monotonic, sleep
from uuid import uuid4


def run(sql,call,accounts,site,other,product,draft,approve_po,receive,propose,reviewed,act,evidence,restart,browser_enabled):
    before=datetime.now(timezone.utc)-timedelta(minutes=1)
    sql(f"""
        INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
        VALUES ('{other}','{accounts['purchasing'][0]}','MEMBER','{accounts['primary'][0]}','B4 synthetic allocation');
        INSERT INTO stock_balances(id,warehouse_id,product_id,quantity,updated_at)
        VALUES (gen_random_uuid(),'{site}','{product}',100,now()),(gen_random_uuid(),'{other}','{product}',50,now());
        """)
    for warehouse,actor,qty in ((site,"primary",100),(other,"peer",50)):
        opening=call("POST","/inventory/openings",actor,{"productId":product,"warehouseId":warehouse,"quantity":qty,
              "reserved":0,"carryingValue":1000,"cutoff":before.isoformat(),"reconciliationReference":"B4 signed synthetic count",
              "financeCutoffReference":"B4 signed synthetic period"},(201,))
        call("POST",f"/inventory/openings/{opening}/approve","finance",None,(204,))

    def pool(warehouse,qty,value,reserved=0):
        actual=sql(f"SELECT quantity,known_value,reserved_qty FROM stock_balances WHERE product_id='{product}' AND warehouse_id='{warehouse}'")
        assert tuple(map(Decimal,actual.split("|")))==(Decimal(qty),Decimal(value),Decimal(reserved)),actual
        print("POOL", "A" if warehouse==site else "B",actual)

    pool(site,100,1000)
    pool(other,50,1000)
    po=draft(product,100,14)
    line=po["items"][0]["id"]
    approve_po(po,[{"lineId":line,"warehouseId":site,"quantity":60},{"lineId":line,"warehouseId":other,"quantity":40}])
    first=receive(po,50,45)
    pool(site,145,1630)
    c=reviewed(propose(first,5))
    assert act(c,"POST","warehouse")["state"]=="POSTED"
    pool(site,140,1560)
    held=act(propose(first,1),"VERIFY_SITE","primary",note="Receipt source checked")
    assert act(held,"REVIEW_FINANCE","finance",financeEvidence=evidence | {"obligation":"UNKNOWN"})["state"]=="FINANCE_HOLD"
    pool(site,140,1560)
    po_path=f"/purchase-orders/{po['id']}"
    summary=lambda:call("GET",po_path,"purchasing")["items"][0]["receiptTotals"]
    totals=summary()
    assert (totals["grossPhysical"],totals["netPhysical"],totals["netAccepted"],totals["receivingAuthority"],totals["commercialOutstanding"])==(50,45,40,50,60),totals
    receive(po,10,10)
    receive(po,40,40,destination=other,actor="peer")
    pool(site,150,1700)
    pool(other,90,1560)
    totals=summary()
    assert (totals["grossPhysical"],totals["netPhysical"],totals["netAccepted"],totals["receivingAuthority"],totals["commercialOutstanding"])==(100,95,90,0,10),totals
    prior=call("GET",po_path+"/receiving-plans","purchasing")[0]["id"]
    plan=call("POST",po_path+"/receiving-reconciliation","purchasing",{"action":"REALLOCATE","commitmentEvidence":"Surviving synthetic commitment",
        "plan":{"expectedRevision":prior,"defaultWarehouseId":site,"reason":"Restore only evidenced five physical units","allocations":[]}},(201,))
    call("POST",po_path+f"/receiving-plans/{plan}/approve","manager",None,(204,))
    if browser_enabled:
        import transfer_smoke as support
        browser=support.Browser()
        try:
            browser.go("/login")
            browser.actor(accounts["manager"][1],"/goods-receipts")
            browser.button("View","tbody tr",first["receiptNumber"])
            browser.expect(browser.has("Receiving authority 5",support.browser_tools.DIALOG),"Manager sees approved restored quota")
            browser.expect(browser.has("Gross 100 physical",support.browser_tools.DIALOG),"Historical gross is shown separately")
            from base64 import b64decode
            png=browser.call("Page.captureScreenshot",format="png")["data"]
            # The existing Chrome harness owns this disposable browser profile.
            screenshots=support.ROOT/"artifacts/phase30b-b4"
            (screenshots/"receiving-authority.png").write_bytes(b64decode(png))
            print("PASS browser confirms gross physical and current approved authority on manager receipt detail")
        finally:
            browser.socket.close()
    receive(po,5,5)
    free=draft(product,5,0)
    free_line=free["items"][0]["id"]
    call("POST",f"/purchase-orders/{free['id']}/replacement-links","purchasing",{"replacementLine":free_line,"originalLine":line,
          "rejectedReceiptLine":first["items"][0]["id"],"arrangement":"FREE","financeReviewer":accounts["finance"][0],
          "commercialEvidence":"Synthetic supplier verified free replacement"})
    call("POST",f"/replacement-reviews/{free_line}","finance",{"costEvidence":"Evidenced synthetic zero purchase cost","valuationUnitCost":0})
    approve_po(free,default=other)
    receive(free,5,5,destination=other,actor="peer")
    totals=summary()
    assert (totals["grossPhysical"],totals["netPhysical"],totals["netAccepted"],totals["freeReplacementCoverage"],totals["commercialOutstanding"])==(105,100,95,5,0),totals
    pool(site,155,1770)
    pool(other,95,1560)

    # Seed a quoted draft to reuse the normal confirmation/reservation workflow.
    # Pricing is a separate acceptance regression, and no stock reservation is seeded.
    customer,order,order_line=[str(uuid4()) for _ in range(3)]
    sql(f"""
        INSERT INTO customers(id,code,name) VALUES ('{customer}','B4-C','B4 fixture customer');
        INSERT INTO sales_orders(id,order_number,customer_id,warehouse_id,order_date,status,payment_type,subtotal,total_amount)
          VALUES ('{order}','B4-SO','{customer}','{site}',CURRENT_DATE,'DRAFT','CASH',2600,2600);
        INSERT INTO sales_order_items(id,sales_order_id,product_id,quantity,unit_price,line_total)
          VALUES ('{order_line}','{order}','{product}',130,20,2600);
        """)
    order_path=f"/sales-orders/{order}"
    call("POST",order_path+"/confirm","manager",{})
    pool(site,155,1770,130)
    transfer=call("POST","/inventory/transfers","warehouse",{"sourceWarehouseId":site,"destinationWarehouseId":other,
          "items":[{"productId":product,"quantity":31}],"notes":"B4 integrated custody"},(201,))
    path=f"/inventory/transfers/{transfer['id']}"

    def command(name,actor,expected=(200,),**body):
        return call("POST",path+f"/commands/{name}",actor,{"commandId":str(uuid4()),"revision":1,**body},expected)

    command("RESERVE","warehouse",(409,))
    call("POST",order_path+"/cancel","manager",{"reason":"B4 sales commitment released"})
    command("RESERVE","warehouse")
    command("RELEASE","warehouse",(404,))
    command("RELEASE","primary")
    sent=command("DISPATCH","warehouse",custodian="B4 verified courier",evidence="Synthetic sealed handover")
    assert (sent["custody"][0]["shippedQuantity"],sent["custody"][0]["shippedValue"])==(31,354)
    pool(site,124,1416)
    unsafe=reviewed(propose(first,1))
    assert act(unsafe,"POST","warehouse")["holdReason"]=="DEPENDENT_OR_RESERVED_INVENTORY"
    partial=command("RECEIVE","peer",evidence="B4 partial intake",kind="DAMAGED",location="B quarantine",
                    lines=[{"lineId":transfer["items"][0]["id"],"quantity":30,"rejectedQuantity":1}])
    assert partial["custody"][0]["remainingQuantity"]==1 and Decimal(str(partial["custody"][0]["remainingValue"]))==Decimal("11.419355")
    pool(other,125,"1902.580645")
    command("CLOSE","primary",(409,),evidence="Unresolved custody")
    discrepancy=partial["discrepancies"][0]["id"]
    loss=os.environ.get("B4_CUSTODY_LOSS")=="1"
    finance={"financeReviewerId":accounts["finance"][0]} if loss else {}
    command("PROPOSE","warehouse",caseId=discrepancy,disposition="LOSS" if loss else "RETURN",evidence="Verified disposition evidence",**finance)
    command("CONFIRM_SOURCE","primary",caseId=discrepancy,evidence="Independent source verification")
    command("CONFIRM_DESTINATION","peer",caseId=discrepancy,evidence="Independent destination verification")
    if loss:
        command("RESOLVE","primary",(409,),caseId=discrepancy,evidence="Reject unapproved loss")
        command("APPROVE_LOSS","finance",caseId=discrepancy,evidence="Independent documented loss approve")
        command("RESOLVE","primary",caseId=discrepancy,evidence="Apply recorded loss")
        command("CLOSE","primary",evidence="Reconciled approved custody loss")
        pool(site,124,1416)
        pool(other,125,"1902.580645")
        assert sql(f"SELECT sum(quantity),sum(known_value) FROM stock_balances WHERE product_id='{product}'")=="249.000|3318.580645"
        assert sql(f"SELECT sum(remaining_quantity),sum(remaining_value) FROM transfer_custody c JOIN stock_transfer_items i ON i.id=c.line_id WHERE i.transfer_id='{transfer['id']}'")=="0.000|0.000000"
        print("PASS integrated approved loss: 249 units and 3318.580645 EGP, explicit 11.419355 EGP loss, zero in transit")
        return
    command("RESOLVE","primary",caseId=discrepancy,evidence="Returned one unit to source custody")
    pool(site,125,"1427.419355")
    pool(other,125,"1902.580645")

    # A synthetic delay makes the in-flight close observable before the restart.
    sql(f"""CREATE FUNCTION b4_fixture_delay() RETURNS trigger LANGUAGE plpgsql AS $$
       BEGIN IF NEW.id='{transfer['id']}' AND NEW.status='CLOSED' THEN PERFORM pg_sleep(2); END IF;
       RETURN NEW; END $$;
       CREATE TRIGGER b4_fixture_delay BEFORE UPDATE ON stock_transfers FOR EACH ROW EXECUTE FUNCTION b4_fixture_delay();""")
    close={"commandId":str(uuid4()),"revision":1,"evidence":"No remaining discrepancy or custody"}
    endpoint=path+"/commands/CLOSE"
    with ThreadPoolExecutor(max_workers=1) as workers:
        pending=workers.submit(call,"POST",endpoint,"primary",close)
        end=monotonic()+5
        while monotonic()<end:
            if sql("SELECT count(*) FROM pg_stat_activity WHERE wait_event='PgSleep'")!="0": break
            sleep(.1)
        else: raise AssertionError("Expected an in-flight close transaction")
        closed=pending.result(timeout=10)
    assert closed["status"]=="CLOSED"
    assert closed["custody"][0]["remainingQuantity"]==closed["custody"][0]["remainingValue"]==0
    assert sql(f"SELECT sum(quantity),sum(known_value) FROM stock_balances WHERE product_id='{product}'")=="250.000|3330.000000"
    print("PASS B4 integrated business scenario: 250.000 units | 3330.000000 EGP | 0 in transit")

    unknown=sql("SELECT id FROM products WHERE sku='B3C'")
    verified_zero=sql("SELECT id FROM products WHERE sku='B3R'")
    sql(f"""INSERT INTO stock_balances(id,warehouse_id,product_id,quantity,updated_at)
        VALUES (gen_random_uuid(),'{site}','{unknown}',1,now()),(gen_random_uuid(),'{site}','{verified_zero}',1,now());""")
    zero_open=call("POST","/inventory/openings","primary",{"productId":verified_zero,"warehouseId":site,
           "quantity":1,"reserved":0,"carryingValue":0,"cutoff":before.isoformat(),
           "reconciliationReference":"Synthetic zero valuation proof","financeCutoffReference":"Synthetic signed cutoff"},(201,))
    call("POST",f"/inventory/openings/{zero_open}/approve","finance",None,(204,))
    valuation={item["productId"]:item for item in call("GET",f"/inventory/balances?warehouseId={site}","primary")}
    assert valuation[unknown]["carryingValue"] is None and valuation[verified_zero]["carryingValue"]==0
    assert valuation[unknown]["valuationState"]=="PENDING_OPENING" and valuation[verified_zero]["valuationState"]=="KNOWN"
    today=datetime.now(timezone.utc).date().isoformat()
    workspace=call("GET",f"/analytics/workspace?from={today}&to={today}","manager")["current"]
    assert workspace["companyInventoryValue"] is None and workspace["inventoryKnownValueSubtotal"]==3330
    print("PASS verified-zero and unknown opening stay distinct in site balances and company reporting")

    tables=("inventory_operations","transfer_events","transfer_custody","stock_balances","purchase_orders",
            "receipt_compensations","operation_reviews","audit_events")
    def fingerprints():
        return {table:sql(f"SELECT count(*),md5(coalesce(string_agg(to_jsonb(t)::text,',' ORDER BY to_jsonb(t)::text),'')) FROM {table} t") for table in tables}

    sql(f"""INSERT INTO assistant_usage_events(user_id,started_at) VALUES ('{accounts['finance'][0]}',now()-interval '7 days');
            INSERT INTO registration_rate_windows(source_key,window_start,attempts) VALUES ('b4-fixture',now()-interval '7 days',1);""")
    saved=fingerprints()
    restart("write-hold")
    assert call("GET",path,"primary")["status"]=="CLOSED"
    call("GET",path,"finance",None,(404,))
    call("POST",endpoint,"primary",close,(503,))
    call("POST",po_path+"/cancel","manager",None,(503,))
    call("POST","/purchase-orders","purchasing",{"supplierId":po["supplierId"],"orderDate":po["orderDate"],
         "items":[{"productId":product,"quantity":1,"unitCost":1}]},(503,))
    assert fingerprints()==saved
    assert sql("SELECT count(*) FROM assistant_usage_events WHERE started_at<now()-interval '6 days'")=="1"
    assert sql("SELECT count(*) FROM registration_rate_windows WHERE source_key='b4-fixture'")=="1"
    restart("resume")
    assert call("POST",endpoint,"primary",close)["status"]=="CLOSED"
    call("POST",endpoint,"primary",close | {"evidence":"Changed close"},(409,))
    assert fingerprints()==saved
    draft(product,1,1)
    print("PASS packaged hold/recovery: drained closure, scoped reads, database write denial, preserved fingerprints, safe replay and resumed writes")
