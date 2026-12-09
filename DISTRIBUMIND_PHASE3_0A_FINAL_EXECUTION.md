# Phase 3.0-A final rollout execution preparation

**Release prepared. Stop at the operational cutover approval gate.** Existing technical and isolated verification stands. No broad audit or isolated migration replay was performed. The operational database is still V32.

## Release and owner packet

- [Packaged Spring Boot JAR](artifacts/phase30a-release/v33-20261209T175218Z-aec5a5/backend-build/target/distribumind-backend-0.1.0.jar) and [SHA-256 list](artifacts/phase30a-release/v33-20261209T175218Z-aec5a5/SHA256SUMS.txt). JAR SHA-256 is dd7a1c8f5a87ca749994d4521b6e00d3501e09f51a9ff0d3514f26d440de7ba4. Offline Maven package exited 0 using a separate source copy. The executable manifest, ZIP CRC, configuration resource and all 33 migration files were checked. V33 matched source byte-for-byte. Existing backend regression evidence was reused.
- The static frontend in the same release directory built successfully with API origin http://localhost:8080. The package has no operational credentials or backup. Spring expects protected DB_USERNAME, DB_PASSWORD and JWT_SECRET at runtime. The CMD blocks set explicit endpoints and leave the AI provider unreachable for cutover acceptance. Controlled browser access uses http://localhost:5173 and the backend remains on loopback.
- [Nine reconciliation records, actual accounts and exact UI actions](artifacts/phase30a-release/v33-20261209T175218Z-aec5a5/OWNER_RECONCILIATION.md). The targeted read-only check confirmed the previous findings and shows DistribuMind Warehouse is already Cairo's primary. Keep that term, consider DistribuMind Purchase for Cairo Purchasing, and assign confirmed receiving staff before opening receiving. Leave development accounts and the other sites held unless the owner confirms an operational purpose.
- [Verified 83-path manifest](artifacts/phase30a-release/v33-20261209T175218Z-aec5a5/verified-83-path-manifest.txt) and [previous scoped readiness report](DISTRIBUMIND_PHASE3_0A_CONTROLLED_ROLLOUT.md). This runbook and the release artifacts are outside the manifest. The persistent checkpoint is already included. Index remains empty.

## Conditions for opening workflows

| Mandatory when the workflow opens | May remain held |
|---|---|
| Confirm a fresh frozen-writes V32 backup, isolated restoration, V33 migration and preservation checks. Obtain explicit owner authorization before applying V33 to the operational database. | Extra warehouse sites, demo transactions, development accounts, and inactive products can remain unavailable. |
| For each activated warehouse, confirm the real eligible primary and scoped staff. For procurement, confirm authorized Purchasing, independent commercial Manager, and assigned receiving staff before opening actual receiving. | Sites without staff and unauthorized roles remain held. Two-site demonstration uses isolated fixtures and does not require a second operational site. |
| Dispatch requires assigned coordinator and driver, compliant vehicle weight and volume ratings, and verified kg/m3 per shipped product base unit against posted fulfilment. | With no registered vehicle or verified measurements, leave dispatch unavailable. No vehicle or product record needs to be invented. |

## Sequential Windows CMD runbook

All commands that write to the operational database are for the owner **after explicit cutover approval**. Use a controlled maintenance window. Enter real credentials only using the existing protected deployment environment. In blocks run in separate windows, copy the applicable path variables and credentials to that window. Treat every nonzero exit, failed migration, unexpected identity or changed fingerprint as a stop condition.

### 1. Verify artifacts and pause writers

Use a new timestamp in RUN_ID for each attempt. Do not run a backup across business writes and call it the cutover snapshot. Restrict ingress and pause integrations. In the known operational backend console, press **Ctrl+C** and let Spring exit cleanly. If hosted as a Windows service, locate the configured service name, confirm its executable and stop only that service using the commands below. A browser or frontend process can be stopped in its own console. Leave PostgreSQL running.

```bat
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind"
set "RELEASE=%CD%\artifacts\phase30a-release\v33-20261209T175218Z-aec5a5"
set "JAR=%RELEASE%\backend-build\target\distribumind-backend-0.1.0.jar"
set "PGBIN=C:\Program Files\PostgreSQL\17\bin"
set "RUN_ID=REPLACE_WITH_UNIQUE_TIMESTAMP"
set "RUN=%CD%\artifacts\backups\cutover-%RUN_ID%"
set "BACKUP=%RUN%\distribumind-v32.dump"
if exist "%RUN%" exit /b 1
mkdir "%RUN%"
certutil -hashfile "%JAR%" SHA256
jar tf "%JAR%" | findstr /C:"BOOT-INF/classes/db/migration/V33__delivery_capacity_verification.sql"
if errorlevel 1 exit /b 1
netstat -ano -p tcp | findstr /C:":8080" /C:":5173"
```

For a registered backend service only, use its confirmed service name instead of the placeholder.

```bat
set "DM_BACKEND_SERVICE=REPLACE_WITH_CONFIRMED_SERVICE_NAME"
sc qc "%DM_BACKEND_SERVICE%"
sc stop "%DM_BACKEND_SERVICE%"
sc query "%DM_BACKEND_SERVICE%"
```

Confirm port 8080 no longer listens and the service is stopped. The following source checks use PGPASSWORD loaded from the verified operational read/backup credential. Review the results for other clients with write access. Resolve unexpected sessions before continuing. Confirm the Docker port is 5433 and that the first SQL result is distribumind|on|32.

```bat
set "RO=-c default_transaction_read_only=on -c lock_timeout=5000 -c statement_timeout=60000"
docker port distribumind-postgres 5432/tcp
docker exec -e PGPASSWORD -e "PGOPTIONS=%RO%" distribumind-postgres psql -XAtw -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" -d distribumind -v ON_ERROR_STOP=1 -c "select current_database(),current_setting('transaction_read_only'),(select max(version::int) from flyway_schema_history where success)"
docker exec -e PGPASSWORD -e "PGOPTIONS=%RO%" distribumind-postgres psql -XAtw -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" -d distribumind -v ON_ERROR_STOP=1 -c "select pid,application_name,state from pg_stat_activity where datname=current_database() and pid<>pg_backend_pid() and backend_type='client backend'"
```

### 2. Obtain and retain the exact frozen backup

```bat
python -B "%RELEASE%\fingerprint.py" 5433 distribumind "%DB_USERNAME%" 32 "%RUN%\source-v32.json"
if errorlevel 1 exit /b 1
docker exec -e PGPASSWORD -e "PGOPTIONS=%RO%" distribumind-postgres pg_dump -w -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" -d distribumind -Fc --no-owner --no-acl --lock-wait-timeout=5000 > "%BACKUP%"
if errorlevel 1 exit /b 1
"%PGBIN%\pg_restore.exe" --list "%BACKUP%" > "%BACKUP%.toc"
if errorlevel 1 exit /b 1
certutil -hashfile "%BACKUP%" SHA256
set "PGPASSWORD="
```

### 3. New isolated restore of that backup

Use a second set of protected rehearsal credentials. Confirm ports 55464 and 18864 have no listeners before proceeding. initdb prompts for a new rehearsal database password. Bind both processes to loopback.

```bat
set "REHEARSAL=%RUN%\postgres"
netstat -ano -p tcp | findstr /C:":55464" /C:":18864"
"%PGBIN%\initdb.exe" -D "%REHEARSAL%" -U owner_rehearsal -W --auth=scram-sha-256 --encoding=UTF8 --locale=C
if errorlevel 1 exit /b 1
start "Phase 3.0-A isolated PostgreSQL" /min "%PGBIN%\postgres.exe" -D "%REHEARSAL%" -h 127.0.0.1 -p 55464
"%PGBIN%\psql.exe" -XAt -h 127.0.0.1 -p 55464 -U owner_rehearsal -d postgres -c "select current_user,inet_server_port(),current_setting('data_directory')"
```

Require owner_rehearsal, 55464 and the new directory before continuing.

```bat
"%PGBIN%\createdb.exe" -h 127.0.0.1 -p 55464 -U owner_rehearsal --template=template0 dm_rehearsal
if errorlevel 1 exit /b 1
"%PGBIN%\pg_restore.exe" -h 127.0.0.1 -p 55464 -U owner_rehearsal -d dm_rehearsal --no-owner --no-acl --exit-on-error --single-transaction "%BACKUP%"
if errorlevel 1 exit /b 1
python -B "%RELEASE%\fingerprint.py" 55464 dm_rehearsal owner_rehearsal 32 "%RUN%\rehearsal-v32.json" "%RUN%\source-v32.json"
if errorlevel 1 exit /b 1
```

Supply the rehearsal PGPASSWORD for the fingerprint command. In a dedicated isolated backend CMD, load the rehearsal DB_PASSWORD and a distinct valid JWT_SECRET through the secret mechanism.

```bat
set "DB_URL=jdbc:postgresql://127.0.0.1:55464/dm_rehearsal"
set "DB_USERNAME=owner_rehearsal"
set "SERVER_ADDRESS=127.0.0.1"
set "SERVER_PORT=18864"
set "AI_SERVICE_BASE_URL=http://127.0.0.1:18865"
set "AI_SERVICE_TOKEN="
java -jar "%JAR%"
```

Use the preflight CMD and rehearsal PGPASSWORD for verification. The fingerprint helper confirms the target, read-only state, expected successful Flyway version and compares all existing columns. V33's additive fields are excluded from the comparison only. Files are created exclusively, so choose a different output filename for a rerun.

```bat
curl.exe --fail --show-error http://127.0.0.1:18864/actuator/health
python -B "%RELEASE%\fingerprint.py" 55464 dm_rehearsal owner_rehearsal 33 "%RUN%\rehearsal-v33.json" "%RUN%\source-v32.json"
if errorlevel 1 exit /b 1
"%PGBIN%\psql.exe" -X -h 127.0.0.1 -p 55464 -U owner_rehearsal -d dm_rehearsal -v ON_ERROR_STOP=1 -f "%RELEASE%\diagnostics.sql" > "%RUN%\rehearsal-diagnostics.txt"
if errorlevel 1 exit /b 1
set "PGPASSWORD="
```

Require health UP and preservation success. Review diagnostics and sign off. Stop the rehearsal backend with Ctrl+C and then use "%PGBIN%\pg_ctl.exe" -D "%REHEARSAL%" -m fast -w stop after confirming the directory.

### 4. Explicit owner authorization gate, then apply V33 and restart

Keep ingress and business writes paused. Verify the reconstructed V32 rollback pair and preserve the approved runtime configuration. Use a **separate operational backend CMD**, load the actual protected DB_USERNAME/DB_PASSWORD/JWT_SECRET, and confirm the correct database address. Ensure port 18865 is unused. These commands start Spring and run Flyway against the operational database.

```bat
set "DB_URL=jdbc:postgresql://127.0.0.1:5433/distribumind"
set "SERVER_ADDRESS=127.0.0.1"
set "SERVER_PORT=8080"
set "CORS_ALLOWED_ORIGINS=http://localhost:5173"
set "AI_SERVICE_BASE_URL=http://127.0.0.1:18865"
set "AI_SERVICE_TOKEN="
java -jar "%JAR%"
```

In the preflight CMD, use the operational password and check health and preservation **before any configuration edits**.

```bat
curl.exe --fail --show-error http://localhost:8080/actuator/health
python -B "%RELEASE%\fingerprint.py" 5433 distribumind "%DB_USERNAME%" 33 "%RUN%\operational-v33.json" "%RUN%\source-v32.json"
if errorlevel 1 exit /b 1
"%PGBIN%\psql.exe" -X -h 127.0.0.1 -p 5433 -U "%DB_USERNAME%" -d distribumind -v ON_ERROR_STOP=1 -f "%RELEASE%\diagnostics.sql" > "%RUN%\operational-diagnostics.txt"
if errorlevel 1 exit /b 1
set "PGPASSWORD="
```

Once healthy and preserved, start the packaged UI for controlled localhost access from the repository root in a new CMD. Use the verified local Vite dependency without fetching packages. The preview process is for the controlled acceptance session. For ordinary service, serve the same static build using the owner's existing static host and approved listener configuration. Keep optional AI disabled unless separately authorized and configured.

```bat
Frontend\node_modules\.bin\vite.cmd preview --host localhost --port 5173 --strictPort --outDir "%RELEASE%\frontend"
```

Visit http://localhost:5173. Apply approved UI assignments and measurements only after operational data approval. Open only the workflows the owner accepts.

### 5. Rollback if needed

Keep ingress closed and stop V33 cleanly. If any post-cutover business or configuration write occurred, preserve both sides and reconcile before restarting against a restored database. A backup restore by itself would omit later writes. For rollback before such writes, use the verified PostgreSQL container and the approved recovery role/password. Use a new database name and preserve the V33 database intact. The recovery role must be allowed to create and own the restored schema or the owner must explicitly provision equivalent grants for the V32 service account.

```bat
set "ROLLBACK_DB=distribumind_v32_rollback_%RUN_ID%"
docker exec -e PGPASSWORD distribumind-postgres createdb -w -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" --template=template0 "%ROLLBACK_DB%"
if errorlevel 1 exit /b 1
docker exec -i -e PGPASSWORD distribumind-postgres pg_restore -w -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" -d "%ROLLBACK_DB%" --no-owner --no-acl --exit-on-error --single-transaction < "%BACKUP%"
if errorlevel 1 exit /b 1
python -B "%RELEASE%\fingerprint.py" 5433 "%ROLLBACK_DB%" "%DB_USERNAME%" 32 "%RUN%\rollback-v32.json" "%RUN%\source-v32.json"
if errorlevel 1 exit /b 1
set "PGPASSWORD="
```

The existing Backend/target JAR is V30 and is unsuitable for this restored database. Use the verified reconstructed recovery JAR and matching frontend. The owner must accept the recovery limitations below before authorizing cutover. Keep V33 stopped and verify port 8080 is available. In the recovery backend console, carry over the exact ROLLBACK_DB name. Use the database service account with the confirmed grants, load DB_PASSWORD and JWT_SECRET securely, and ensure port 18865 is unused so the provider stays unavailable during recovery.

```bat
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind"
set "RECOVERY=%CD%\artifacts\phase30a-recovery\v32-753d7be10b"
set "RECOVERY_JAR=%RECOVERY%\backend\target\distribumind-backend-0.1.0.jar"
set "ROLLBACK_DB=REPLACE_WITH_THE_VERIFIED_ROLLBACK_DB_NAME"
certutil -hashfile "%RECOVERY_JAR%" SHA256
jar tf "%RECOVERY_JAR%" | findstr /C:"BOOT-INF/classes/db/migration/V32__return_and_adjustment_scope.sql"
if errorlevel 1 exit /b 1
jar tf "%RECOVERY_JAR%" | findstr /C:"BOOT-INF/classes/db/migration/V33__"
if not errorlevel 1 exit /b 1
set "DB_URL=jdbc:postgresql://127.0.0.1:5433/%ROLLBACK_DB%"
set "SERVER_ADDRESS=127.0.0.1"
set "SERVER_PORT=8080"
set "CORS_ALLOWED_ORIGINS=http://localhost:5173"
set "AI_SERVICE_BASE_URL=http://127.0.0.1:18865"
set "AI_SERVICE_TOKEN="
java -jar "%RECOVERY_JAR%"
```

Require SHA-256 14d92bd1c726d7382c1fe09fc271a82e1ec8974ed53718002f39b0f23b8d4017. In the preflight CMD, verify UP and fingerprint again using the restored database's read credentials. Do this before signing in, since login can create refresh-session rows.

```bat
curl.exe --fail --show-error http://localhost:8080/actuator/health
if errorlevel 1 exit /b 1
python -B "%RELEASE%\fingerprint.py" 5433 "%ROLLBACK_DB%" "%DB_USERNAME%" 32 "%RUN%\rollback-after-start-v32.json" "%RUN%\source-v32.json"
if errorlevel 1 exit /b 1
set "PGPASSWORD="
Frontend\node_modules\.bin\vite.cmd preview --host localhost --port 5173 --strictPort --outDir "%RECOVERY%\frontend"
```

Use the matching recovery frontend at http://localhost:5173. Verify login, site scope and historical records with authorized users. Keep new dispatch unavailable. Keep the migrated V33 database and logs intact. If any writes occurred after cutover, follow the earlier freeze and reconciliation gate before any restore becomes authoritative.


## Short manual acceptance on the isolated restore

1. Admin opens **Warehouses > site > Assignments**, retains or selects an eligible primary, adds the explicitly designated Warehouse staff and Purchasing member, and activates with a recorded reason. Keep the peer assigned only to its own site in the isolated verification.
2. Purchasing opens **Purchase orders > New purchase order**, creates a real or approved isolated test draft and selects **Allocate receiving quantities**. Specify the site and a reason, submit allocation, then submit the PO. A distinct authorized Manager reviews lines and destinations and selects **Approve**. Confirm the preparer cannot approve their own request.
3. Assigned Warehouse staff open **Goods receipts > New goods receipt**, choose the PO/site and enter a quantity below the approved remainder. Save the draft and select **Post receipt**. In **Inventory > Balances** verify accepted stock increased exactly once. In **Movements** verify one positive entry. Check the PO remains partially received with the correct site remainder. Purchasing cannot post.
4. Switch to an isolated peer account. Verify peer lists do not include the receipt and peer attempts to receive or access it are refused. If exercising a transfer, the source primary releases an independently requested transfer, source-only cannot receive, and destination-only cannot release. Verify the destination can receive once and both ledgers reflect only authorized records.
5. With verified isolated test measurements and an assigned coordinator and driver, create and assign a delivery plan. Confirm a within-limit load can dispatch and an exceeded weight or volume refuses dispatch with the plan still assigned. Confirm unknown inputs remain held, and Manager-only and Admin-only users cannot dispatch. In the operational launch with no registered vehicles, verify the workflow stays unavailable.

This walkthrough is an owner execution checklist. Use disposable data for test posts and negative cases. No operational rollout, repository staging or Phase 3.0-B work was initiated.


## Rollback readiness and owner rehearsal evidence

**READY WITH CONDITIONS.** Owner must accept the limited reconstructed recovery mode and explicitly authorize cutover. The earlier V32 rollback launcher assumption is superseded by the verified recovery pair above.

- Owner reports a successful frozen backup and V32-to-V33 rehearsal on isolated PostgreSQL 17, restore port 55464 and backend port 18864. Owner recorded successful V33 Flyway, UP, all 53 fingerprints preserved and diagnostics success. Backup was independently checksum-verified at artifacts/backups/cutover-20261209-2010/distribumind-v32.dump, 166436 bytes, SHA-256 e296cb49c243fdd401cae3f37743d43fc1623b31658e050c020d5dbf736258d7. The operational database remained V32 per owner.
- The preserved V30 JAR has migrations V1 through V30 and SHA-256 297dbeb77a13db0f87e7b035181a0927991764115b4309ce23b2c1ef44fbdce4. No authentic historical V32 pair was identified in the retained artifacts, local Git history or build checkpoints examined. The V33 JAR retains SHA-256 dd7a1c8f5a87ca749994d4521b6e00d3501e09f51a9ff0d3514f26d440de7ba4.
- Reconstructed V32 uses the current verified application source and unchanged V1 through V32 migrations, plus pre-V33 catalog and vehicle DTOs/mappings/repositories from HEAD. The isolated source removes V33-only schema queries and fields across the delivery service, catalog and user-facing forms. It retains V32 assignment, role, approval and warehouse checks. The backend refuses new dispatch even for an assigned coordinator, and the matching frontend removes the dispatch action and displays the hold. Legacy dimensions still display as legacy measurements and cannot authorize dispatch. This is a source-based recovery release, with a generated reconstruction script and source copies retained in the private release directory.
- Same-major targeted validation on cached PostgreSQL 16.16. Fresh pristine restore of the owner's backup validated all 32 migrations, applied none, returned UP and preserved all 53 existing-table fingerprints after startup. A distinct fixture clone passed real password login, nine authenticated business reads, expected V32 product payload, dispatch HTTP 409 without state change, and Chrome rendering of the packaged frontend. The unchanged V33 release also applied exactly V33 on a separate PostgreSQL 16.16 restore, returned UP and preserved all 53 fingerprints. Neither Java build was connected to the operational database during this work.
- Limitations. New dispatch and V33 measurement verification are unavailable until a V33 deployment. Recovery acceptance is targeted to startup, authentication, existing business reads, record preservation and the safety hold. Restore from a known V32 backup only, never onto an already migrated database. Operations needing unsupported functions or intervening writes require owner disposition. AI external services were excluded from testing.
- [Recovery JAR](artifacts/phase30a-recovery/v32-753d7be10b/backend/target/distribumind-backend-0.1.0.jar), [matching recovery ZIP](artifacts/phase30a-recovery/v32-753d7be10b/distribumind-v32-recovery.zip), [per-file checksums](artifacts/phase30a-recovery/v32-753d7be10b/SHA256SUMS.txt) and [ZIP checksum](artifacts/phase30a-recovery/v32-753d7be10b/PACKAGE_SHA256.txt). ZIP SHA-256 508f3d29f3225286e80d2fbfa5825ea69532a879026893c15963bf3829d0f42e. Keep paired assets together and outside Git.

## Authorized operational cutover evidence

Owner approval covered the reconstructed V32 recovery hold and the operational V32-to-V33 migration. The preflight found PostgreSQL 16.16 on local port 5433, Flyway V32, zero peer database clients, and clear backend/frontend ports. The approved frozen archive matched its SHA-256 and current source fingerprints, so a new backup was unnecessary. Both release pairs also passed checksum verification.

Verified package applied one migration, V33, with no failed Flyway history entries. Operational Actuator returned UP at http://localhost:8080/actuator/health. All 53 application table fingerprints matched their V32 snapshots before browser sign-in. Handover diagnostics ran read-only and rolled back. Three active catalog warehouses remain held, two active products have unverified dispatch measurements, zero vehicles are registered and no independent approvals are pending. Anonymous warehouse read was refused with the expected frontend CORS origin.

The verified frontend is serving at http://localhost:5173. Every served bundle file matched the frozen build, and the login route resolved to the same app. Authenticated read-only acceptance awaits an owner session because operational account passwords were not provided. No operator credentials were collected. Record-preservation evidence is under ignored artifacts/backups/operational-v33-20261209T183918Z. The documented V32 recovery pair and original frozen backup are retained. The 83-path implementation manifest is intact and the Git index remains empty.

**Operational cutover PASS.** The owner signed in with an existing account at http://localhost:5173 and confirmed authorized reads. The final comparison showed only one expected refresh-session record added after sign-in. Every business table still matched the post-migration fingerprints. Before sign-in all 53 tables matched the frozen V32 source. Flyway remains V33. The backend and frontend are left running for owner review. No warehouse activation, assignments, measurement verification or test business posts were made. Keep the current three sites on hold until explicitly approved, with Cairo the proposed first site. No operational dispatch until the approved vehicle, role and product evidence exists.

The Git checkpoint is ready for owner review against the existing 83-path manifest. Staging and commit remain pending separate owner authorization. Live post-cutover snapshots are now authoritative for any subsequent recovery planning. Preserve the frozen V32 backup, both binary pairs and the post-sign-in evidence. If rollback is considered, reconcile intervening writes before restricting service to a restored database.

## Final acceptance and Git checkpoint

**Closure READY.** Cairo configuration and live V33 health confirmed by read-only inspection. Giza and Dev Test remain held. Authenticated business testing and browser writes used only the isolated configured clone. Ten ordered, three posted, seven remaining. The 12 requested workflow and authorization checks passed. Delivery safety retains prior isolated evidence and remains an operational configuration hold. The final run found no application defect. The isolated backend, frontend, browser and Docker database were stopped, with the operational backend and frontend retained.

Evidence is under ignored artifacts/phase30a-final-acceptance/20261209T185211Z-101aba. Matching PostgreSQL 16 archive SHA-256 80d376dba85c3611b60000af2362ade5c04126e9f5298edafa9975a212678f53. The backup, role snapshot, before/after fingerprints, fixture probe and browser captures stay private and outside Git.

### Exact reviewed staging set

[85 included paths](artifacts/phase30a-final-acceptance/20261209T185211Z-101aba/phase30a-git-include.txt) preserve the previous 83-file set and add DISTRIBUMIND_PHASE3_0A_CONTROLLED_ROLLOUT.md and DISTRIBUMIND_PHASE3_0A_FINAL_EXECUTION.md. All tracked changes are covered. [Four visible exclusions](artifacts/phase30a-final-acceptance/20261209T185211Z-101aba/phase30a-git-exclude.txt) include the Arabic study guide, Arabic SRS/UML starter, malformed pre-existing roadmap filename and separate Phase 3.0-B plan. Keep ignored credentials, backups, database directories, logs, release builds and private test artifacts excluded. No common credential signatures or binary/generated files were found in the intended set. Main backend source matches the verified V33 package input.

After explicit owner approval, run in Windows CMD:

```bat
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind"
git --literal-pathspecs add --pathspec-from-file="artifacts\phase30a-final-acceptance\20261209T185211Z-101aba\phase30a-git-include.txt"
git diff --cached --check
git diff --cached --name-only
git diff --cached --stat
```

Review the staged set against the 85-path list and inspect the patch before authorizing the commit. Recommended commit message is feat: enforce warehouse authorization and vehicle safety for Phase 3.0-A. No staging, commit or Phase 3.0-B work performed.
