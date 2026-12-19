# Dynamic Operations Research mathematical formulation

**Historical acceptance update · 18 December 2026.** The owner subsequently approved Decision Intelligence terminology and removal of live formulation panels from the user interface. The mathematical implementation, solver constraints and technical verification are retained. [Current Decision Intelligence checkpoint](DECISION_INTELLIGENCE_EMBEDDED_OPTIMIZATION_CHECKPOINT.md)

Task 1 builds on the [accepted OR foundation](ACADEMIC_OR_FOUNDATION.md) and the [Advanced AI checkpoint](ADVANCED_AI_INTEGRATION_CHECKPOINT.md). It adds a live Mathematical formulation section between Scenario setup and Optimization results. The section and solve request use the same normalized payload. Edits clear results and abort any pending request. No application dependency, Java solver, authorization rule, or migration changed.

| Model | Displayed formulation |
|---|---|
| Linear programming | Maximize or minimize the weighted sum. Show signed coefficients, free or bounded real and integer variables, and equality, lower, upper and two-sided constraints. |
| Transportation | One nonnegative variable per eligible lane, minimum shipping cost, supply ceilings and destination equalities. |
| Warehouse allocation | The same minimum-cost structure, using available stock ceilings and exact demand at each destination. |
| Resource allocation | The same minimum-cost structure, using provider capacities and exact requirements. |
| EOQ | Analytical cost minimization using annual ordering and holding costs. Show the continuous square-root calculation, the adjacent whole-unit comparison rule when selected, and the verified quantity and annual cost substitution. |

The numerical view marks missing required values with a question mark. Explicit zero coefficients are valid. Zero-valued terms in unsolved expansions are omitted for readability. The solved expansion includes zero allocations and uses the returned assignments and objective. The Java service remains authoritative for final validation, feasibility, constraint activity, nearest-bound slack and baseline comparison. Continuous EOQ previews show a browser approximation. The solved values come from Java. Removing a source or destination leaves any dependent lanes editable and flagged until they are relinked or removed.

## Changed files

- `Frontend/src/features/optimization/MathematicalFormulation.jsx`
- `Frontend/src/features/optimization/formulation.js`
- `Frontend/src/features/optimization/formulation.test.js`
- `Frontend/src/features/optimization/OptimizationPage.jsx`
- `Frontend/src/features/optimization/optimization.css`
- `verification/academic_priority/or_formulation.py`
- `verification/academic_priority/or_workspace.py`
- `docs/OR_MATHEMATICAL_FORMULATION_CHECKPOINT.md`

## Verification and recovery

On 14 December 2026, ESLint, all 21 frontend tests and the production build passed. Nine of those tests cover the five formulation types and their input and solution states. Chrome verified all five models, immediate coefficient and constraint changes, adding and removing rows, missing input, infeasibility, cleared substitutions, the link from results to the substitution, and the 390 px layout. The accepted Advanced AI backend package was reused on a fresh disposable PostgreSQL cluster. The standard and alternate owner previews stayed running.

- Transportation returned EGP 3,100 against the EGP 6,000 baseline, saving EGP 2,900. The displayed substitution was 5(200) + 7(300) + 12(0).
- The other linear model objectives were EGP 420 for linear programming, EGP 320 for warehouse allocation, and EGP 2,960 for resource allocation.
- EOQ returned a continuous order size of 1,000 at EGP 2,000 per year. The separate whole-unit case returned 2 at EGP 8 per year.
- The build is `artifacts/academic-priority/or-formulation-build-23461130`, with pointer `artifacts/academic-priority/or-formulation-build.txt`. The browser screenshots and numerical assertions are under `artifacts/academic-priority/or-formulation-verify-b1242e05ae`.

The verification runner uses PostgreSQL on 55491, Java on 18891, Vite on 15891, and Chrome on 19891.

```cmd
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind-Priority"
python -B verification\academic_priority\or_formulation.py --fresh
```
