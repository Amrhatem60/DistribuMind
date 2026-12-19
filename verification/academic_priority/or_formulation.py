"""Check the live OR formulations against isolated solver results and capture Chrome evidence."""

import json
import sys

import or_workspace as priority

BUILD_POINTER = "or-formulation-build.txt"
ADDITIONAL_VERSIONS = (44, 45, 46)
RUN_PREFIX = "or-formulation-verify-"
FORMULATION_VERIFICATION = True


def check_legacy_login(sql, support, password, populated):
    assert not populated


def add_fixtures(sql, password, product):
    return password


def smoke(run, env, sql, support, password, original):
    api = support.http.api
    account = api("POST", "/auth/login", body={"email": priority.MANAGER, "password": password})[1]
    before = priority.operational_fingerprint(sql)
    process = priority.launch(run, "chrome", [
        str(support.CHROME_EXE), "--headless=new", "--disable-gpu", "--no-first-run",
        "--remote-debugging-address=127.0.0.1", f"--remote-debugging-port={priority.CHROME_PORT}",
        f"--user-data-dir={run / 'chrome'}", "about:blank",
    ], env)
    browser = None
    results = {}
    try:
        support.wait_http(support.CHROME + "/json/list", process, "Chrome")
        browser = support.Browser()
        browser.call("Emulation.setDeviceMetricsOverride", width=1440, height=1080, deviceScaleFactor=1, mobile=False)
        browser.call("Emulation.setEmulatedMedia", features=[{"name": "prefers-reduced-motion", "value": "reduce"}])
        browser.go("/login")
        browser.actor(account, priority.ROUTE)
        browser.expect(browser.has("Inputs need attention", ".or-formulation"), "Incomplete scenario")

        def text(scope, part):
            browser.expect(browser.has(part, scope), part)

        def formula(field, part):
            browser.expect(
                f"Boolean(document.querySelector('[data-formula={field}]')?.textContent.replace(/\\s/g, '').includes({json.dumps(part)}))",
                part,
            )

        def count(field, total):
            browser.expect(f"document.querySelectorAll('[data-formula={field}]').length === {total}", field)

        def editor(label, value):
            browser.field(f'[aria-label="{label}"]', value, "form")

        def reset(model):
            browser.field(".or-fields label:first-child select", model, "form")
            browser.button("Load demonstration", ".or-form")

        def solve(objective):
            browser.button("Solve scenario", ".or-form")
            text(".or-output", "Optimal")
            text(".or-output", objective)
            text(".or-formulation", "At the optimal solution")

        def screenshot(name, selector=".or-formulation"):
            browser.js(f"document.querySelector({json.dumps(selector)}).scrollIntoView({{block:'start',behavior:'instant'}})")
            priority.shot(browser, run, name)

        reset("TRANSPORTATION")
        formula("objective", "Z=5x1+7x2+12x3")
        count("variable", 3)
        count("constraint", 4)
        solve("3,100 EGP")
        formula("evaluation", "Z=5(200)+7(300)+12(0)=EGP3,100")
        text(".or-output", "2,900 EGP")
        text(".or-output", "6,000 EGP")
        text(".or-output", "Constraint utilization")
        browser.js("document.querySelector('.or-evaluation-link').click()")
        browser.expect("location.hash === '#or-objective-evaluation'", "Results link to objective substitution")
        screenshot("transportation-formulation")
        screenshot("transportation-results", ".or-output")
        results["transportation"] = {"objective": 3100, "baseline": 6000, "savings": 2900}
        browser.call("Emulation.setDeviceMetricsOverride", width=390, height=844, deviceScaleFactor=1, mobile=True)
        browser.expect("innerWidth === 390 && document.documentElement.scrollWidth <= 391", "Mobile width")
        screenshot("transportation-mobile")
        browser.call("Emulation.setDeviceMetricsOverride", width=1440, height=1080, deviceScaleFactor=1, mobile=False)

        editor("Unit cost 1", "9")
        formula("objective", "Z=9x1+7x2+12x3")
        count("evaluation", 0)
        text(".or-output", "No solution yet")
        editor("Supply 1", "250")
        formula("constraint", "x1≤250")
        editor("Required quantity 1", "510")
        text(".or-formulation", "510")
        for label in ("Add source", "Add demand", "Add lane"):
            browser.button(label, ".or-form")
        count("constraint", 6)
        count("variable", 4)
        text(".or-formulation", "Inputs need attention")
        editor("Source name 4", "Backup")
        editor("Supply 4", "30")
        editor("Demand name 2", "New hub")
        editor("Required quantity 2", "30")
        editor("Lane label 4", "Backup to new hub")
        editor("Lane source 4", "Backup")
        editor("Lane demand 4", "New hub")
        editor("Unit cost 4", "18")
        editor("Lane baseline quantity 4", "0")
        formula("objective", "+18x4")
        text(".or-formulation", "Backup → New hub")
        for label in ("Remove lane 4", "Remove demand 2", "Remove source 4"):
            selector = f'[aria-label="{label}"]'
            browser.js(f"document.querySelector({json.dumps(selector)}).click()")
        count("constraint", 4)
        count("variable", 3)
        editor("Required quantity 1", "1700")
        browser.button("Solve scenario", ".or-form")
        text(".or-output", "Infeasible")
        count("evaluation", 0)

        for model, objective, filename in (("LINEAR", "420 EGP", "linear-formulation"),
                                           ("WAREHOUSE", "320 EGP", "warehouse-formulation"),
                                           ("RESOURCE", "2,960 EGP", "resource-formulation")):
            reset(model)
            solve(objective)
            screenshot(filename)
            results[model.lower()] = objective
            if model == "LINEAR":
                editor("Constraint 1 coefficient for Standard kits", "-3")
                formula("constraint", "−3x1+2x2≤16")
                count("evaluation", 0)
                editor("Constraint lower bound 1", "2")
                formula("constraint", "2≤−3x1+2x2≤16")
                browser.button("Add variable", ".or-form")
                count("variable", 3)
                text(".or-formulation", "coefficient for x3 is missing")
                browser.js('document.querySelector(\'[aria-label="Remove variable 3"]\').click()')
                count("variable", 2)
                browser.button("Add constraint", ".or-form")
                count("constraint", 3)
                browser.js('document.querySelector(\'[aria-label="Remove constraint 3"]\').click()')
                count("constraint", 2)
                browser.field(".or-fields label:nth-child(4) select", "MINIMIZE", "form")
                text(".or-formulation", "Minimize the objective")

        reset("EOQ")
        text(".or-formulation", "Analytical model")
        formula("eoq-root", "2×10000×100")
        solve("2,000 EGP / year")
        text(".or-formulation", "Verified order size 1,000")
        formula("evaluation", "C(1,000)")
        screenshot("eoq-formulation")
        results["eoq"] = {"quantity": 1000, "annualCost": 2000}
        browser.js("document.querySelector('.or-toggles input').click()")
        editor("Annual demand", "2")
        editor("Ordering cost per order", "3")
        editor("Annual holding cost per unit", "5")
        count("evaluation", 0)
        text(".or-formulation", "positive integer")
        solve("8 EGP / year")
        text(".or-formulation", "Verified order size 2")
        screenshot("eoq-whole-unit")
        results["eoqWhole"] = {"quantity": 2, "annualCost": 8}
    finally:
        if browser:
            browser.socket.close()
        if process.poll() is None:
            process.terminate()
            process.wait(timeout=15)
    assert priority.operational_fingerprint(sql) == before, "Formulation verification changed ERP records"
    (run / "formulation-results.json").write_text(json.dumps(results, indent=2), encoding="utf-8")
    print("PASS five OR models, live edits, row changes, infeasibility, EOQ and desktop/mobile Chrome", flush=True)


if __name__ == "__main__":
    priority.main(sys.modules[__name__])
