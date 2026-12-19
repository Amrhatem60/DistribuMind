"""Read-only views and Mock OTP security checks on the running persistent academic demo."""

from pathlib import Path
import json
import os
import socket
import sys
from urllib.error import HTTPError
from urllib.request import Request, urlopen

import or_workspace as priority
import phase_e

sys.path.insert(0, str(priority.ROOT / "verification/phase30b"))
import transfer_smoke as support

API = "http://127.0.0.1:18892"
UI = "http://127.0.0.1:15892"
CDP = 19892
support.CHROME = f"http://127.0.0.1:{CDP}"
support.browser_tools.UI = UI
support.http.ORIGIN = API


def run():
    with urlopen("http://127.0.0.1:18092/ready", timeout=5) as response:
        assert json.load(response)["mode"] == "mock", "Persistent acceptance needs explicit Mock AI."
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", CDP))
    output = Path((priority.ARTIFACTS / "final-build.txt").read_text(encoding="utf-8-sig").strip()).resolve(strict=True)
    assert output.is_relative_to(priority.ARTIFACTS.resolve())
    evidence = output / "persistent-browser"
    evidence.mkdir(exist_ok=True)

    def mode(headers, status):
        req = Request(API + "/auth/otp/mode", headers=headers)
        try:
            with urlopen(req, timeout=5) as response:
                assert status == 200 and json.load(response) is True
        except HTTPError as exc:
            assert exc.code == status

    mode({"Origin": UI}, 200)
    mode({"Origin": "http://127.0.0.1:15890"}, 403)
    mode({"X-Forwarded-Host": "other.invalid"}, 404)
    mode({"Forwarded": "for=127.0.0.1"}, 404)

    api = support.http.api
    token = lambda role: phase_e.login(api, f"demo.{role}@distribumind.test")["accessToken"]
    admin, finance, warehouse, root = (token(role) for role in ("admin", "finance", "warehouse.cairo", "super"))
    api("GET", "/api/v1/invoices", expected=(401,))
    api("GET", "/api/v1/invoices", admin, expected=(403,))
    api("GET", "/api/v1/invoices", finance)
    api("GET", "/api/v1/analytics/dashboard", root)
    api("GET", "/api/v1/warehouses/62000000-0000-0000-0000-000000000002", warehouse, expected=(404,))
    process = priority.launch(evidence, "chrome", [str(support.CHROME_EXE), "--headless=new", "--no-first-run",
                              "--disable-gpu", f"--remote-debugging-port={CDP}",
                              "--remote-debugging-address=127.0.0.1", f"--user-data-dir={evidence / 'profile'}",
                              "about:blank"], os.environ.copy())
    browser = None
    try:
        support.wait_http(support.CHROME + "/json/list", process, "Chrome")
        browser = support.Browser()
        browser.call("Emulation.setDeviceMetricsOverride", width=1920, height=1080, deviceScaleFactor=1, mobile=False)
        phase_e.authenticate(browser, "demo.manager@distribumind.test")
        browser.expect(browser.has("Business dashboard", ".page-content"), "Persistent Mock OTP login")
        browser.expect(browser.has("25,922", ".page-content"), "Default December dashboard")
        priority.shot(browser, evidence, "manager-dashboard-1080p")
        browser.go("/what-if")
        browser.expect(browser.has("What-If Scenarios", ".page-content"), "Existing What-If")
        priority.shot(browser, evidence, "saved-what-if")
        (evidence / "permissions.json").write_text(json.dumps({"mockOtp": "PASS", "managerBrowserLogin": "PASS",
            "defaultDecemberSales": 25922, "forwarded": 404, "foreignOrigin": 403, "anonymousInvoices": 401,
            "adminInvoices": 403, "financeInvoices": 200, "superDashboard": 200, "otherWarehouse": 404}, indent=2))
    finally:
        if browser:
            browser.socket.close()
        if process.poll() is None:
            process.terminate()
            process.wait(timeout=20)
    print("PASS persistent Mock OTP login, endpoint scopes and December dashboard")


if __name__ == "__main__":
    run()
