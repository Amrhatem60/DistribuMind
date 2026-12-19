"""Verify or preview printable sales invoices using the guarded priority launcher."""

from decimal import Decimal
import json
from pathlib import Path
import struct
import sys
from time import monotonic, sleep
from urllib.request import urlopen
from uuid import uuid4
import zlib

import or_workspace as priority
import phase_e

BUILD_POINTER = "invoice-build.txt"
ADDITIONAL_VERSIONS = (44, 45, 46)
RUN_PREFIX = "invoice-verify-"
PREVIEW_POPULATED = True
SUPER, ADMIN = phase_e.SUPER, phase_e.ADMIN
BRAND = "Example Distribution Company (Demo)"
ADDRESS = "Synthetic business address, Cairo"
ARABIC_DESCRIPTION = "قطعة تجريبية"
LEGACY_NUMBER = "HIST-INVOICE-001"
DEMO_NUMBER = "DEMO-INVOICE-001"
INVOICES = "/api/v1/invoices"


def configure_environment(run, env):
    def chunk(kind, payload):
        return (struct.pack(">I", len(payload)) + kind + payload
                + struct.pack(">I", zlib.crc32(kind + payload)))
    # Test-only mark with two high contrast colors, distinct from ERP branding.
    width, height = 144, 38
    rows = b"".join(bytes([0]) + b"".join(
        b"\x14\x2b\x49" if x < 48 else b"\x31\x5d\x87" for x in range(width)
    ) for _ in range(height))
    mark = run / "synthetic-issuer.png"
    mark.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b""))
    env.update(INVOICE_ISSUER_NAME=BRAND, INVOICE_ISSUER_ADDRESS=ADDRESS, INVOICE_ISSUER_LOGO_PATH=str(mark))


def seed_document(sql, product, invoice_number, line_count):
    customer, invoice = str(uuid4()), str(uuid4())
    sql(f"""BEGIN;
        INSERT INTO customers(id,code,name,address)
          VALUES ('{customer}','{invoice_number}','Cairo Wholesale Customer (Demo)','Synthetic delivery address');
        INSERT INTO invoices(id,invoice_number,customer_id,issue_date,due_date,total_amount,status)
          VALUES ('{invoice}','{invoice_number}','{customer}',current_date,current_date+15,27.00*{line_count},'UNPAID');
        INSERT INTO invoice_items(invoice_id,product_id,quantity,unit_price,discount_amount,line_total)
          SELECT '{invoice}','{product}',2.375,12.00,1.50,27.00 FROM generate_series(1,{line_count});
        COMMIT;""")
    return invoice


def prepare_upgrade(sql, start_backend, password, support):
    base = Path((priority.ARTIFACTS / "phase-e-build.txt").read_text(encoding="utf-8-sig").strip()).resolve(strict=True)
    assert base.is_relative_to(priority.ARTIFACTS.resolve())
    jar = base / "target/distribumind-backend-0.1.0.jar"
    priority.verify_package(jar, (44, 45))
    backend = start_backend("baseline-v45", jar)
    assert sql("SELECT max(version::int) FROM flyway_schema_history WHERE success") == "45"
    product = priority.fixtures(sql, password)
    fixture = add_fixtures(sql, password, product)
    fixture["legacy"] = seed_document(sql, product, LEGACY_NUMBER, 65)
    cols = phase_e.original_columns(sql)
    # The preservation fingerprint includes V40+ Flyway history from the actual V45 baseline.
    original = fingerprint(sql, cols)
    backend.terminate()
    backend.wait(timeout=15)
    return product, (cols, original), fixture


def fingerprint(sql, columns):
    def without_v46(statement):
        return sql(statement.replace("version::integer <= 39", "version::integer <= 45"))
    return phase_e.fingerprint(without_v46, columns)


def verify_original(sql, original):
    cols, before = original
    after = fingerprint(sql, cols)
    assert before == after, [name for name in before if before[name] != after[name]]
    print(f"PASS populated V45 to V46 upgrade preserved {len(cols)} original table fingerprints", flush=True)


def check_legacy_login(sql, support, password, populated):
    phase_e.check_legacy_login(sql, support, password, populated)


def add_fixtures(sql, password, product):
    # Populate the normal preview identities using the previously accepted Phase E fixture.
    fixture = phase_e.add_fixtures(sql, password, product)
    fixture["product"] = product
    return fixture


def populate_preview(sql, fixture, run):
    from base64 import b64encode

    product = fixture["product"]
    sql(f"""UPDATE products SET description='Demonstration of a quoted wholesale item and issued line discount.'
        WHERE id='{product}';""")
    invoice = seed_document(sql, product, DEMO_NUMBER, 65)
    # This preview-only row is already issued synthetic test data. Normal issue is tested through Billing.
    logo_data = "data:image/png;base64," + b64encode((run / "synthetic-issuer.png").read_bytes()).decode()
    brand = json.dumps({"name": BRAND, "address": ADDRESS, "logoData": logo_data})
    sql(f"""INSERT INTO invoice_documents(invoice_id,snapshot)
        VALUES ('{invoice}',invoice_document_snapshot('{invoice}',CAST('{brand}' AS jsonb),15,false));""")
    fixture["preview"] = invoice


def stabilize_support(support):
    # The reusable Phase C browser workflow has historical standalone port defaults.
    # Import it before resetting its shared browser/API helpers to the priority contract.
    sys.path.insert(0, str(priority.ROOT / "verification/phase30c"))
    import acceptance as phase_c
    support.http.ORIGIN = priority.API
    support.browser_tools.UI = priority.UI
    support.CHROME = f"http://{priority.HOST}:{priority.CHROME_PORT}"
    return phase_c


def demo_role(sql, email, name, customer_id=None):
    uid = str(uuid4())
    sql(f"""INSERT INTO users(id,full_name,email,password_hash) VALUES ('{uid}','{name}','{email}','!fixture');
        INSERT INTO user_roles SELECT '{uid}',id FROM roles WHERE name='SALES_REP';""")
    if customer_id:
        sql(f"UPDATE customers SET sales_rep_id='{uid}' WHERE id='{customer_id}'")


def get_document(api, token, invoice, status=(200,)):
    return api("GET", f"{INVOICES}/{invoice}/document", token, expected=status)[1]


def check_issued(api, sql, actors, original):
    issued_id = sql(f"""SELECT i.id FROM invoices i JOIN sales_orders s ON s.id=i.sales_order_id
                        WHERE s.customer_id='{original["customer"]}'""")
    finance = actors["finance"][1]["accessToken"]
    invoice = api("GET", f"{INVOICES}/{issued_id}", finance)[1]
    doc = get_document(api, finance, issued_id)
    snap = doc["snapshot"]
    assert not snap["legacy"] and snap["issuer"]["name"] == BRAND and snap["issuer"]["logoData"].startswith("data:image/png")
    assert snap["customer"]["name"] == "C3 test customer"
    assert snap["lines"][0]["sku"] == "C3-SKU" and len(snap["lines"]) == 1
    assert snap["lines"][0]["description"] == ARABIC_DESCRIPTION
    assert Decimal(snap["lines"][0]["quantity"]) == 50 and Decimal(snap["lines"][0]["unitPrice"]) == 20
    assert Decimal(snap["discountTotal"]) == 0 and Decimal(snap["subtotal"]) == 1000
    assert Decimal(snap["total"]) == Decimal(str(invoice["invoice"]["total"])) == 1000
    assert doc["status"] == invoice["invoice"]["status"] == "PAID"
    assert snap["dueDate"] == invoice["invoice"]["dueDate"] and snap["termsDays"] == 30
    sql(f"""UPDATE products SET description='Live product edit',name='Renamed live catalog item'
        WHERE id='{original["product"]}';
        UPDATE customers SET name='Renamed live customer',address='Changed after issue'
        WHERE id='{original["customer"]}';
        DO $$ BEGIN
          BEGIN
            UPDATE invoice_documents SET snapshot='{{"changed":true}}' WHERE invoice_id='{issued_id}';
            RAISE EXCEPTION 'Snapshot update unexpectedly succeeded';
          EXCEPTION WHEN check_violation THEN NULL;
          END;
        END $$;""")
    assert get_document(api, finance, issued_id) == doc

    assigned, outsider = "invoice-assigned@example.test", "invoice-unassigned@example.test"
    demo_role(sql, assigned,"Assigned sales rep",original["customer"])
    demo_role(sql, outsider,"Unassigned sales rep")
    assert get_document(api, phase_e.login(api, assigned)["accessToken"], issued_id) == doc
    get_document(api, phase_e.login(api, outsider)["accessToken"], issued_id, (404,))
    get_document(api, actors["peer"][1]["accessToken"], issued_id, (403,))
    get_document(api, None, issued_id, (401,))
    return invoice["invoice"]["number"], issued_id


def download(browser, run, number):
    output = run / f"{number}.pdf"
    browser.expect(browser.has("Download PDF", "dialog"), "PDF export ready")
    view = browser.js("""(() => {
      const region = document.querySelector('.invoice-preview')
      return [region.querySelector('iframe').src, ...Array.from(region.querySelectorAll('a'), a => a.href)]
    })()""")
    assert all(url == view[0] and url.startswith("blob:") for url in view)
    browser.call("Browser.setDownloadBehavior", behavior="allow", downloadPath=str(run))
    browser.js("document.querySelector('.invoice-preview a[download]').click()")
    deadline = monotonic() + 15
    while not output.is_file() and monotonic() < deadline:
        sleep(0.2)
    assert output.is_file(), f"Browser download missing for {number}"
    return output


def pdf_check(path, page_count, text, branding=False, item_marker=None, item_count=1):
    from pypdf import PdfReader

    reader = PdfReader(path)
    assert len(reader.pages) >= page_count
    counted = 0
    table_pages = 0
    for index, page in enumerate(reader.pages):
        assert abs(float(page.mediabox.width) - 595.28) < 0.2
        assert abs(float(page.mediabox.height) - 841.89) < 0.2
        page_text = " ".join(page.extract_text().split())
        if item_marker and item_marker in page_text:
            counted += page_text.count(item_marker)
            table_pages += 1
            assert all(label in page_text for label in ("Product / description", "Unit price", "Net amount"))
        else:
            assert index == len(reader.pages) - 1 and "Invoice total" in page_text
    assert counted == item_count and table_pages >= page_count
    whole = " ".join(" ".join(page.extract_text().split()) for page in reader.pages)
    for value in text:
        assert value in whole, (value, whole[:1250])
    if branding:
        assert len(reader.pages[0].images) > 0
    return len(reader.pages)


def print_view(browser, support):
    url = browser.js("document.querySelector('.invoice-preview a[target=_blank]').href")
    browser.call("Runtime.evaluate", expression="document.querySelector('.invoice-preview a[target=_blank]').click()", userGesture=True)
    deadline = monotonic() + 10
    while monotonic() < deadline:
        with urlopen(support.CHROME + "/json/list", timeout=2) as response:
            if any(tab["url"] == url and tab["type"] == "page" for tab in json.load(response)):
                return
        sleep(0.2)
    raise AssertionError("The print action did not open the preview PDF in the browser viewer")


def smoke(run, env, sql, support, fixture, original):
    api = support.http.api
    phase_c = stabilize_support(support)
    process = priority.launch(run, "chrome", [str(support.CHROME_EXE), "--headless=new", "--disable-gpu", "--no-first-run",
                              "--remote-debugging-address=127.0.0.1", f"--remote-debugging-port={priority.CHROME_PORT}",
                              f"--user-data-dir={run / 'chrome'}", "about:blank"], env)
    browser = None
    records = {}
    try:
        support.wait_http(support.CHROME + "/json/list", process, "Chrome")
        if not original:
            finance = phase_e.login(api, priority.FINANCE)
            assert get_document(api, finance["accessToken"], fixture["preview"])["snapshot"]["issuer"]["name"] == BRAND
            browser = support.Browser()
            browser.go("/login")
            browser.actor(finance, "/invoices")
            browser.button("View", "tbody tr", DEMO_NUMBER)
            browser.button("Preview printable invoice", "dialog")
            result = download(browser, run, DEMO_NUMBER)
            pages = pdf_check(result, 2, (DEMO_NUMBER, BRAND, "OR-DEMO-SKU", "EGP 1,755.00"),
                              branding=True, item_marker="OR-DEMO-SKU", item_count=65)
            (run / "invoice-result.json").write_text(json.dumps({"freshPreviewPages": pages}, indent=2), encoding="utf-8")
            print("PASS fresh V46 install and the downloadable demo invoice used by preview", flush=True)
            return
        tested = {}

        def seed():
            data = phase_c.fixtures(sql, lambda email: phase_e.login(api, email))
            tested["actors"], _, tested["product"], tested["customer"], _ = data
            sql(f"""UPDATE products SET description='{ARABIC_DESCRIPTION}' WHERE id='{tested["product"]}'""")
            return data

        records["orderToCash"] = phase_c.browser_workflow(run, seed, sql,
                                  lambda invoice, token: get_document(api, token, invoice, (404,)))
        number, invoice_id = check_issued(api, sql, tested["actors"], tested)
        finance = tested["actors"]["finance"][1]
        browser = support.Browser()
        browser.call("Emulation.setDeviceMetricsOverride", width=1440, height=1080, deviceScaleFactor=1, mobile=False)
        browser.actor(finance, "/invoices")
        for label, id_ in [(number, invoice_id)] + ([(LEGACY_NUMBER, fixture["legacy"])] if original else []):
            browser.button("View", "tbody tr", label)
            browser.button("Preview printable invoice", "dialog")
            downloaded = download(browser, run, label)
            if id_ == invoice_id:
                records["brandedPages"] = pdf_check(downloaded, 1,
                    (label, BRAND, "C3 test customer", "C3-SKU", "EGP 1,000.00", "PAID", "قطعة", "تجريبية"),
                    branding=True, item_marker="C3-SKU")
                priority.shot(browser, run, "invoice-preview")
                print_view(browser, support)
            else:
                legacy = get_document(api, finance["accessToken"], id_)["snapshot"]
                assert legacy["legacy"] and legacy["issuer"] is None and len(legacy["lines"]) == 65
                assert Decimal(legacy["discountTotal"]) == Decimal("97.50")
                assert Decimal(legacy["subtotal"]) == Decimal("1852.50") and Decimal(legacy["total"]) == Decimal("1755.00")
                records["legacyPages"] = pdf_check(downloaded, 2, (label, "2.375", "1.50", "EGP 1,755.00"),
                    item_marker="Historical product", item_count=65)
                priority.shot(browser, run, "historical-preview")
            browser.button("Close", "dialog")
            browser.saved()
        records["dataPreserved"] = len(original[0]) if original else None
    finally:
        if browser:
            browser.socket.close()
        process.terminate()
        process.wait(timeout=15)
    (run / "invoice-result.json").write_text(json.dumps(records, indent=2), encoding="utf-8")
    print("PASS printable invoice authorization, immutability, downloads and A4 pagination", flush=True)


regression = phase_e.regression

if __name__ == "__main__":
    try:
        priority.main(sys.modules[__name__])
    except KeyboardInterrupt:
        pass
