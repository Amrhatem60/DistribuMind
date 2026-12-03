# Ready-to-use Claude Code prompts

Use these after opening the repository root in Claude Code. Replace bracketed placeholders.

## 1. First repository analysis (no coding)

```text
Read CLAUDE.md, README.md, and the complete source document at docs/project-documentation.pdf, then inspect all relevant Markdown files under docs/. Do not write application code yet. Produce a concise project understanding, module dependency map, database/API risk review, list of Confirmed/Proposed/TBD items, integration plan, and recommended first implementation milestone. Cite exact PDF page numbers for source-derived claims. Do not turn proposals or TBDs into decisions.
```

## 2. Individual developer task

```text
You are working on [MODULE/FEATURE] as [OWNER]. Read CLAUDE.md and the relevant docs first. Before coding, report: confirmed requirements, unresolved decisions, dependencies, tables/entities, API contract, authorization rules, edge cases, files you plan to change, and tests. Do not modify files outside your ownership without asking. Implement only approved scope, add tests, update docs, run the relevant tests, and summarize changed files and results.
```

## 3. Frontend integration

```text
Implement [SCREEN/FEATURE] in the React frontend. Read docs/frontend, docs/api and relevant requirements. Use only the agreed Spring Boot API; never call the AI service or Claude directly from the browser. Do not duplicate business calculations in the UI. Include loading, empty, validation, success and failure states, and respect backend authorization outcomes. If an API contract is missing or ambiguous, identify it instead of inventing it.
```

## 4. Backend module

```text
Implement [BACKEND MODULE]. Read the relevant requirements, architecture, backend structure, database design and API catalogue. Preserve module boundaries and transactional integrity. Validate role and record scope on the backend. Identify any TBD business rule before coding. Add unit/integration tests and update the API documentation.
```

## 5. AI service (Amr)

```text
Work only on the separate stateless Python/FastAPI AI service. Read docs/decision-intelligence and docs/architecture. The service receives scenario inputs and deterministic results from Spring Boot and returns explanatory text. It must not access PostgreSQL, write operational data, calculate authoritative ERP values, or approve decisions. Add input validation, safe prompt construction, timeout/error handling, fallback behavior and tests. Never expose the Claude API key to the frontend.
```

## 6. Integration reviewer

```text
Review the current branch/PR for integration with the rest of DistribuMind. Compare code against CLAUDE.md, requirements, database design and API catalogue. Look for contract mismatches, duplicate business logic, transaction problems, missing authorization/record-scope checks, unsafe stock/payment behavior, circular module dependencies, missing tests and undocumented TBD assumptions. Do not rewrite code immediately; return findings grouped by severity with file references and suggested fixes.
```
