"""Run the warehouse receiving workflow in the dedicated disposable Chrome instance."""
from base64 import b64decode
import json
import re
import secrets
from time import monotonic, sleep
from urllib.request import urlopen
from uuid import uuid4

from websocket import create_connection

from warehouse_api import ORIGIN, ROOT, api, guarded_database, sql

UI = "http://127.0.0.1:15861"
CHROME = "http://127.0.0.1:19861"
DIALOG = 'dialog[open], [role="dialog"]'


class Browser:
    def __init__(self):
        with urlopen(CHROME + "/json/list", timeout=5) as response:
            pages = json.load(response)
        target = next(page for page in pages if page["type"] == "page")
        socket_url = target["webSocketDebuggerUrl"]
        assert socket_url.startswith("ws://127.0.0.1:19861/devtools/page/")
        self.socket = create_connection(socket_url, timeout=10, suppress_origin=True)
        self.sequence = 0

    def call(self, method, **params):
        self.sequence += 1
        self.socket.send(json.dumps({"id": self.sequence, "method": method, "params": params}))
        while True:
            reply = json.loads(self.socket.recv())
            if reply.get("id") == self.sequence:
                if "error" in reply:
                    raise RuntimeError(reply["error"].get("message", "Chrome command failed"))
                return reply["result"]

    def js(self, expression):
        reply = self.call("Runtime.evaluate", expression=expression, returnByValue=True)
        if "exceptionDetails" in reply:
            raise RuntimeError("Browser expression failed")
        return reply["result"].get("value")

    def expect(self, expression, label):
        deadline = monotonic() + 15
        while monotonic() < deadline:
            if self.js(expression):
                return
            sleep(0.15)
        raise AssertionError(f"{label}: {self.js('document.body?.innerText')[-1500:]}")

    def go(self, path):
        previous = self.js("performance.timeOrigin")
        self.call("Page.navigate", url=UI + path)
        self.expect(f"location.origin === {json.dumps(UI)} && "
                    f"performance.timeOrigin !== {previous} && Boolean(document.body)", path)

    def actor(self, session, route):
        assert self.js("location.origin") == UI
        self.js(f"sessionStorage.setItem('distribumind_session', {json.dumps(json.dumps(session))})")
        self.go(route)

    def button(self, label, scope="body", containing=""):
        group = f"[...document.querySelectorAll({json.dumps(scope)})]"
        group += f".filter(node => node.innerText.includes({json.dumps(containing)}))"
        target = (group + ".flatMap(node => [...node.querySelectorAll('button')])"
                  f".find(button => !button.disabled && button.textContent.trim() === {json.dumps(label)})")
        self.expect(f"Boolean({target})", label)
        self.js(f"{target}.click()")

    def field(self, selector, value, scope=DIALOG):
        target = f"document.querySelector({json.dumps(scope)})?.querySelector({json.dumps(selector)})"
        payload = json.dumps(value)
        self.expect(f"Boolean({target}) && ({target}.tagName !== 'SELECT' || "
                    f"[...{target}.options].some(option => option.value === {payload}))", selector)
        self.js(f"""(() => {{
            const field = {target};
            Object.getOwnPropertyDescriptor(Object.getPrototypeOf(field), "value").set.call(field, {payload});
            field.dispatchEvent(new Event(field.tagName === "SELECT" ? "change" : "input", {{bubbles: true}}));
        }})()""")

    def has(self, content, scope="body"):
        return f"Boolean(document.querySelector({json.dumps(scope)})?.innerText.includes({json.dumps(content)}))"

    def saved(self):
        self.expect(f"!document.querySelector({json.dumps(DIALOG)})", "Dialog saved")

    def shot(self, name):
        data = self.call("Page.captureScreenshot", format="png")["data"]
        (ROOT / "artifacts" / f"phase30a-{name}.png").write_bytes(b64decode(data))


def fixtures(db, suffix):
    password = secrets.token_urlsafe(24)
    admin_email = f"demo-admin-{suffix}@phase30a.test"
    sql(db, f"""WITH account AS (INSERT INTO users(full_name,email,password_hash)
        VALUES ('Demo administrator','{admin_email}',crypt('{password}',gen_salt('bf'))) RETURNING id)
        INSERT INTO user_roles SELECT account.id,roles.id FROM account,roles WHERE name='ADMIN';""")

    def login(email):
        return api("POST", "/auth/login", body={"email": email, "password": password})[1]

    admin = login(admin_email)
    people = {"admin": admin}
    for role, name in [("PURCHASING", "buyer"), ("MANAGER", "reviewer"), ("WAREHOUSE", "primary"),
                       ("WAREHOUSE", "receiver"), ("WAREHOUSE", "peer")]:
        email = f"demo-{name}-{suffix}@phase30a.test"
        api("POST", "/api/v1/users", admin["accessToken"],
            {"fullName": f"Demo {name} {suffix}", "email": email, "password": password, "roles": [role]},
            (201,))
        people[name] = login(email)
    supplier, unit, category, product = [str(uuid4()) for _ in range(4)]
    sql(db, f"""BEGIN;
        INSERT INTO suppliers(id,name) VALUES ('{supplier}','Demo supplier {suffix}');
        INSERT INTO units(id,code,name) VALUES ('{unit}','{suffix}','Pieces');
        INSERT INTO categories(id,name) VALUES ('{category}','Demo category {suffix}');
        INSERT INTO products(id,sku,name,unit_id,category_id)
        VALUES ('{product}','{suffix}','Demo product {suffix}','{unit}','{category}');
        COMMIT;""")
    return people, supplier, product


def verify(browser, people, supplier, product, suffix):
    site_name = f"Demo warehouse {suffix}"
    browser.actor(people["admin"], "/warehouses")
    browser.button("Add record")
    for name, value in {"code": suffix, "name": site_name, "address": "Verification fixture"}.items():
        browser.field(f'[name="{name}"]', value)
    browser.button("Save record", DIALOG)
    browser.saved()
    browser.button("Assignments", "tbody tr", site_name)
    browser.expect(browser.has("Assign a primary manager before activating", DIALOG), "Inactive warehouse hold")
    site = next(site for site in api("GET", "/api/v1/warehouses", people["admin"]["accessToken"])[1]
                if site["name"] == site_name)
    site_path = "/api/v1/warehouses/" + site["id"]

    def assignment(action, reason, person=None):
        browser.field("label:first-child select", action)
        if person:
            browser.field("label:nth-child(2) select", people[person]["user"]["id"])
        browser.field("input", reason)
        browser.button("Save change", DIALOG)
        browser.expect(f"Boolean(document.querySelector('dialog button[type=button]:not([disabled])'))", reason)

    assignment("primary", "Establish primary", "primary")
    assignment("member", "Assign receiving staff", "receiver")
    browser.button("Close", DIALOG)
    print("PASS Admin created warehouse and assigned a primary manager and receiving staff", flush=True)

    browser.actor(people["buyer"], "/purchase-orders")
    browser.button("New purchase order")
    browser.field('[name="supplierId"]', supplier)
    browser.field('select[name^="product-"]', product)
    browser.field('input[name^="quantity-"]', "10")
    browser.field('input[name^="cost-"]', "5")
    browser.button("Save draft", DIALOG)
    browser.saved()
    buyer = people["buyer"]["accessToken"]
    order = next(row for row in api("GET", "/api/v1/purchase-orders", buyer)[1]["content"]
                 if row["supplierId"] == supplier)
    number = order["poNumber"]
    browser.button("Allocate receiving quantities", "tbody tr", number)
    browser.expect(browser.has("no receiving warehouse assignment", DIALOG), "Missing-assignment guidance")
    browser.button("Close", DIALOG)

    browser.actor(people["admin"], "/warehouses")
    browser.button("Assignments", "tbody tr", site_name)
    assignment("member", "Assign purchasing", "buyer")
    assignment("status", "Activate verified site")
    browser.expect(browser.has("Operational", "dialog .procurement-note"), "Warehouse activated")
    assert api("GET", site_path, people["admin"]["accessToken"])[1]["operationalActive"]
    browser.shot("warehouse-activation")
    print("PASS Purchasing created PO and saw assignment guidance. Admin granted membership and activated.", flush=True)

    browser.actor(people["buyer"], "/purchase-orders")
    browser.button("Allocate receiving quantities", "tbody tr", number)
    browser.field('[name="default"]', site["id"])
    browser.field('[name="reason"]', "Receive remaining units at the selected warehouse")
    browser.shot("receiving-allocation")
    browser.call("Emulation.setDeviceMetricsOverride", width=390, height=844, deviceScaleFactor=1, mobile=True)
    browser.expect("""(() => {
        const dialog = document.querySelector("dialog[open]");
        const bounds = dialog.getBoundingClientRect();
        return bounds.left >= 0 && bounds.right <= window.innerWidth + 1
            && dialog.scrollWidth <= dialog.clientWidth + 1;
    })()""", "Allocation dialog fits a narrow viewport")
    browser.shot("receiving-allocation-mobile")
    browser.call("Input.dispatchKeyEvent", type="keyDown", key="Tab", code="Tab", windowsVirtualKeyCode=9)
    browser.call("Input.dispatchKeyEvent", type="keyUp", key="Tab", code="Tab", windowsVirtualKeyCode=9)
    browser.expect("Boolean(document.activeElement.closest('dialog[open]'))", "Keyboard focus stays in allocation dialog")
    browser.call("Emulation.setDeviceMetricsOverride", width=1440, height=900, deviceScaleFactor=1, mobile=False)
    browser.button("Submit allocation", DIALOG)
    browser.saved()
    browser.button("Submit", "tbody tr", number)
    browser.button("Submit", DIALOG)
    browser.saved()
    browser.actor(people["reviewer"], "/purchase-orders")
    browser.button("Approve", "tbody tr", number)
    browser.expect(browser.has("10", "dialog details"), "Independent reviewer sees allocation")
    browser.button("Approve", DIALOG)
    browser.saved()
    print("PASS Purchasing proposed site quantities and independent Manager approved", flush=True)

    browser.actor(people["receiver"], "/goods-receipts")
    browser.button("New goods receipt")
    browser.field("label:first-child select", order["id"])
    browser.field('[name="warehouseId"]', site["id"])
    browser.field('input[name^="received-"]:not([type="date"])', "3")
    browser.button("Save draft", DIALOG)
    browser.saved()
    browser.button("Post receipt", "tbody tr", number)
    browser.button("Post receipt", DIALOG)
    browser.saved()
    browser.go("/inventory")
    browser.expect(browser.has(f"Demo product {suffix}", "tbody"), "Balance row")
    assert browser.js("[...document.querySelectorAll('tbody tr')].some(row => "
                      f"row.innerText.includes({json.dumps(site_name)}) && row.cells[2].innerText === '3')")
    browser.button("Movements")
    browser.expect(browser.has(f"Demo product {suffix}", "tbody"), "Movement row")
    assert browser.js("[...document.querySelectorAll('tbody tr')].some(row => "
                      f"row.innerText.includes({json.dumps(site_name)}) && row.cells[3].innerText === '3')")
    browser.shot("receiving-movement")
    browser.actor(people["peer"], "/purchase-orders")
    browser.expect(browser.has("No records found.", "tbody"), "Unassigned peer order list")
    browser.go("/goods-receipts")
    browser.expect(browser.has("No records found.", "tbody"), "Unassigned peer receipt list")
    api("GET", "/api/v1/purchase-orders/" + order["id"], people["peer"]["accessToken"], expected=(404,))
    print("PASS Browser partial receipt, inventory balance and ledger, and peer visibility denial", flush=True)


def guard_ui():
    with urlopen(UI + "/src/services/api.js", timeout=5) as response:
        script = response.read().decode()
    origin = re.search(r'"VITE_API_BASE_URL"\s*:\s*"([^"]+)"', script)
    assert origin and origin[1] == ORIGIN, "Vite must use the disposable Spring instance"


def verify_capacity_browser(manager, coordinator, plan_number):
    guard_ui()
    browser = Browser()
    try:
        browser.go("/login")
        browser.actor(manager, "/deliveries")
        browser.expect(browser.has(plan_number, "tbody"), "Manager can see assigned plan")
        assert browser.js(f"""[...document.querySelectorAll('tbody tr')]
            .find(row => row.innerText.includes({json.dumps(plan_number)})).querySelectorAll('button').length === 1""")
        browser.actor(coordinator, "/deliveries")
        browser.button("Dispatch", "tbody tr", plan_number)
        browser.expect(browser.has("both vehicle limits", DIALOG), "Dispatch capacity guidance")
        assert browser.js("!document.querySelector('dialog [name=overrideReason]')")
        browser.button("Dispatch plan", DIALOG)
        browser.expect(browser.has("weight limit exceeded", DIALOG), "Actionable capacity refusal")
        browser.shot("dispatch-capacity-refusal")
        browser.button("Close", DIALOG)
    finally:
        if browser.js("location.origin") == UI:
            browser.js("sessionStorage.removeItem('distribumind_session')")
            browser.go("/login")
        browser.socket.close()
    print("PASS browser hides Manager dispatch and override input; coordinator sees actionable overweight refusal")


def main():
    db = guarded_database()
    guard_ui()
    suffix = uuid4().hex[:10]
    browser = Browser()
    try:
        browser.go("/login")
        browser.call("Emulation.setDeviceMetricsOverride", width=1440, height=900, deviceScaleFactor=1, mobile=False)
        people, supplier, product = fixtures(db, suffix)
        verify(browser, people, supplier, product, suffix)
    finally:
        if browser.js("location.origin") == UI:
            browser.js("sessionStorage.removeItem('distribumind_session')")
            browser.go("/login")
        browser.socket.close()


if __name__ == "__main__":
    main()
