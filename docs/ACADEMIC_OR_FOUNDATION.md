# Limited Operations Research Foundation

The Operations Research workspace uses the existing Manager role for navigation, the solve API and the reusable service. The API is `POST /api/v1/optimization/solve`. Scenarios are evaluated in memory. The warehouse editor can copy available quantities for one product from the scoped Inventory API and active operational sites. It initializes quantity units and whole-unit handling from the catalog. Users supply demand, eligibility and costs. The application treats imported balances as editable planning snapshots.

## Formulations and numerical checks

- Linear models accept minimization or maximization, signed coefficients, continuous and integer variables, open bounds and two-sided constraints. Each constraint must use compatible units across its terms. A single objective unit applies to all objective contributions.
- Transportation, warehouse and resource allocation share one minimum-cost flow formulation. Each listed eligible source–demand pair supplies one nonnegative decision variable. Supply is a capacity ceiling and each demand is an equality. Warehouse scenarios cover a single item and resources must be interchangeable within a model. Where quantities are indivisible, select whole units. Cost models use one ISO currency code. [MIT Center for Transportation & Logistics](https://courses.edx.org/assets/courseware/v1/b55525a1fd08d95a4a49ef939558f792/asset-v1%3AMITx%2BCTL.SC2x%2B1T2018%2Btype%40asset%2Bblock/MITx_SCx_KeyConcept_SC2x_FV.pdf#page=9)
- EOQ minimizes annual cost `D × S / Q + H × Q / 2`. The continuous solution is `sqrt(2 × D × S / H)`. Verification checks the cost balance at the continuous solution or the cost against adjacent positive whole-unit order sizes. Demand and costs are constant, replenishment arrives in one batch, lead time is known, and the model assumes no shortages, safety stock or quantity discounts. [NBS Quantitative Methods for Management](https://www.govinfo.gov/content/pkg/GOVPUB-C13-e60f2aa953a64816aad4d23e1ec736f8/pdf/GOVPUB-C13-e60f2aa953a64816aad4d23e1ec736f8.pdf#page=12)
- ojAlgo 55.2.0 supports LP and mixed-integer solving in pure Java. Its Java 11 bytecode runs on the backend’s Java 17 baseline, including Windows. Each solve owns its model and uses one integer search worker, a two-second solver time budget and a 20,000-iteration budget. A time-limited run can return a verified feasible incumbent. The service admits two concurrent solves and limits input to 256 KiB, 120 variables or eligible pairs, 80 LP constraints, and 30 sources and demands each. Inputs permit magnitudes up to one billion and six decimal places. [ojAlgo documentation](https://www.ojalgo.org/documentation/) · [Maven Central release](https://central.sonatype.com/artifact/org.ojalgo/ojalgo/55.2.0)
- The verifier recomputes the objective and constraint activities with decimal arithmetic. Continuous bound tolerance is the larger of 1e-7 and 1e-10 times the absolute bound, capped at 1e-4. Objective agreement uses the same absolute and relative thresholds without the cap. Integer quantities must be within 1e-7 of a whole number and are then checked as whole numbers. Models with only integer variables and manually supplied baselines use exact decimal constraint checks. If verification fails, the response withholds the allocation. Optimality and unboundedness depend on the solver's status, including ojAlgo's default integer objective gap context of seven significant digits and eight decimal places. Timing can affect which feasible incumbent is available when a solve reaches its limit. Percentage improvement requires a positive, feasible baseline objective.

## Isolated preview on Windows

With the verified build artifacts still present, run this from the priority worktree root.

```powershell
python -B verification/academic_priority/or_workspace.py --preview
```

Open `http://127.0.0.1:15889/login`. Sign in using the synthetic Manager credentials in the `preview-login.txt` path printed by the launcher. Open **Intelligence → Operations Research** or visit `http://127.0.0.1:15889/operations-research`. Choose a model, select **Load demonstration**, then **Solve scenario**. Stop the preview with Ctrl+C.

For a new checkout, use Maven, Node, Python with `websocket-client`, and PostgreSQL 16 Windows binaries. See the [PostgreSQL Windows binaries page](https://www.postgresql.org/download/windows/). Extract the binaries under `artifacts/academic-priority/dependencies/pg16` or supply their directory with `--pg-bin`. Build into an ignored run directory and record its path for the launcher.

```powershell
$run = New-Item -ItemType Directory -Force ("artifacts/academic-priority/run-" + [guid]::NewGuid().ToString("N").Substring(0, 10))
$run.FullName | Set-Content artifacts/academic-priority/current-run.txt
Copy-Item Backend/pom.xml $run
Copy-Item Backend/src $run -Recurse
mvn.cmd -f "$($run.FullName)/pom.xml" "-Dtest=OptimizationServiceTest" package
if ($LASTEXITCODE) { throw "Backend package failed" }
Push-Location Frontend
try {
    npm.cmd ci
    if ($LASTEXITCODE) { throw "Frontend dependency installation failed" }
    $env:VITE_API_BASE_URL = "http://127.0.0.1:18889"
    npm.cmd run build -- --outDir "$($run.FullName)/frontend-dist"
    if ($LASTEXITCODE) { throw "Frontend build failed" }
} finally {
    Pop-Location
}
```

Omit `--preview` to run the authenticated Chrome/API smoke test. The launcher preflights the reserved ports, validates the disposable database identity, verifies packaged SQL against V1–V39, and writes local evidence under `artifacts/academic-priority`.

## Verification checkpoint

Verified on 13 December 2026 in `feature/academic-priority-features` from baseline `acb2c4c`. The isolated bundle is `artifacts/academic-priority/run-4a585cd259`. Evidence is in `artifacts/academic-priority/verification-bb276530b8`.

- Eight targeted backend tests and nine frontend tests passed. Maven packaging, ESLint and the Vite production build passed.
- Chrome solved all five demos and exercised invalid input, infeasibility, a blocked API request and retry, the ERP stock import, Finance access denial, and responsive rendering at 390 px. The API returned 401 for anonymous callers and 403 for Finance. The transportation result was 200 units from Cairo and 300 from Giza for EGP 3,100, with 48.33% savings against EGP 6,000. EOQ was 1,000 units at EGP 2,000 annual ordering and holding cost.
- The disposable PostgreSQL 16.16 cluster ran on port 55489 and the package contained the original V1–V39 migrations byte for byte. The smoke preserved its synthetic operational fingerprint. The API, UI and database were shut down after verification. The original Phase D checkout remains separate and the staged Git diff is empty.

Phase 3.0-E is the next priority under its existing approval gates.
