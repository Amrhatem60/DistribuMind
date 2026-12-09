# Phase 3.0-A controlled rollout readiness

**Technical readiness: READY. Operational readiness: NOT READY, pending owner acceptance and verified configuration.**

## Backup selection and observed restore

| Check | Result |
|---|---|
| Existing backup inventory | Two December 8 V32 filenames are byte-identical archives from 23:22:19 UTC. The older Backend archive is from December 6. All three passed a full pg_restore table-of-contents listing. |
| Fresh source | Configured PostgreSQL 16.16 at 127.0.0.1:5433, database distribumind, Flyway V32. The source guard showed transaction_read_only=on. The matching pg_dump finished from 17:34:44.394 through 17:34:44.701 UTC on December 9. New archive has 166,344 bytes and SHA-256 a06fd5526552c1b8eabc7638425023a06b87c83b62877256ffc0054bc566fe4d. |
| First attempt | The PostgreSQL 17 client archive emitted pg_attver metadata that the rehearsal server rejected. The single-transaction restore failed without applying a partial restore. Both archives and logs were retained. |
| Successful restore | PostgreSQL 16.16 pg_dump archive listed and restored with exit 0, --exit-on-error and --single-transaction. Restore used a newly initialized loopback cluster at 55463, database phase30a_rollout_pg16 and rehearsal-only role rollout_rehearsal. The guard matched user, database, port and exact data directory. |
| Migration | Flyway applied V33 to this restore only. V32 and V33 history rows show success and no failed rows. Hibernate validated the schema and isolated Spring health returned UP. All 53 application tables had equal counts and existing-column fingerprints before and after V33. |
| Diagnostics | The handover SQL and expanded record checks ran with read-only transactions and rollback. Two current warehouse records were created after the older backup timestamp. The source was accessed for read-only queries and dumps only. |
| Closure | Rehearsal backend and database listeners were shut down. Private restore, archive, fingerprints and reconciliation files are preserved under ignored artifacts/rollout-readiness/20261209T173311Z-e44841a1. |

The archived snapshot captures records committed at the backup boundary. Refresh it after writes are frozen for the eventual cutover. No historical measurements, assignments or approvals were inferred.

## Record reconciliation

| Finding | Result |
|---|---|
| Warehouse readiness | 3 active warehouse catalog records are on operational hold. Two have no valid primary and one has a current primary. All three have no ordinary staff membership. Zero operational warehouses lack a valid primary. |
| Scope and staff | 3 active role-eligible accounts have no current site assignment. They need a duties review, with explicit assignments only where required. Zero unended ineligible assignment terms. |
| Dimensions | All 3 products have positive recorded values that still need unit and evidence verification before dispatch. None had null or nonpositive values in this snapshot. |
| Vehicle capacity | Zero vehicles are registered in this snapshot. Before starting a delivery operation, enter verified ratings for the vehicles actually used. |
| Purchasing | Zero open POs requiring allocation or review, zero problematic active allocations and zero stale or unbound receipt drafts. One cancelled PO, one fully received PO and one posted receipt remain historical. |
| Other open records | Zero open transfers, fulfilments, affected reserved orders, deliveries, returns or pending independent approvals in the checked states. |

[Private record-by-record reconciliation checklist](artifacts/rollout-readiness/20261209T173311Z-e44841a1/RECORD_RECONCILIATION.md) includes the identifier, status, reason, UI workflow, policy and verification for all nine findings. It contains owner records and stays outside Git. Follow the [handover diagnostics](DISTRIBUMIND_PHASE3_0A_HANDOVER.md) on the fresh cutover rehearsal.

## Git checkpoint

Verified all 83 unique entries in the [approved candidate manifest](DISTRIBUMIND_PHASE3_0A_CLOSURE_REVIEW.md). They are present and cover every tracked change. The working branch remains appmod/java-upgrade-precheck-fallback at 59c1201c86cdb5e15f4287d4a95a460722f14bfa, one ahead of the local upstream. The index is empty. Path, binary and common credential-signature scans found no candidate hits, and whitespace checks passed. The backup, restore, data directory, raw queries, private checklist, logs, and local configuration are ignored and excluded. The owner files, separate Phase 3.0-B plan and this additional rollout report are outside the 83-path implementation manifest. The persistent checkpoint is already in the 83-path list and was updated during this assessment.

Recommended manual commit message **feat: enforce warehouse authorization and vehicle safety for Phase 3.0-A**. Review the staged diff independently if and when the owner approves staging. Do not force-add ignored files.

## Owner UI sequence

1. Review the private checklist and confirm which warehouse sites are intended to go operational. In **Warehouses → Assignments**, appoint the missing eligible primaries, preserve the valid recorded primary, add only needed members and activate each ready site explicitly. In **Users**, confirm the three unassigned accounts still need their functional roles before changing permissions. Verify intended access and peer denial using real role sessions.
2. In **Products → Edit**, enter both documented mass in kg and volume in m³ per the catalog base unit. Confirm verification only after checking the source. Leave unverifiable products out of dispatch. In **Vehicles**, add verified kg payload and m³ ratings before enabling delivery. Review an isolated compliant plan and a rejected overload. The measurements are operational safety inputs, and these checks alone do not establish legal compliance.
3. Preserve the historical PO and receipt documents. If a later backup shows open POs, transfer custody, unbound drafts, or independent approvals, follow the relevant handover policy before posting. The current empty results apply only to this snapshot.

## Windows CMD runbook for the owner after explicit rollout approval

Run from Windows CMD on the project machine. Use the previously approved implementation build and retain the current V32 server artifact and configuration separately. Restrict ingress and pause all writers before backup. Close or stop the existing backend from its known service controller or console, and verify no other writers remain. The commands below use the observed local source container and database. Confirm docker port maps 5432/tcp to host port 5433. Load DB_USERNAME, DB_PASSWORD and JWT_SECRET through the deployment secret mechanism without putting values into the commands, notes or shell logs. Set PGPASSWORD from that secret mechanism for the temporary Docker backup and psql commands only. Choose new filenames and directories for every rehearsal or cutover.

### Verify the deployment artifact before freezing service

The existing local target JAR did not contain V32 or V33 when inspected. Preserve the running V32 application and its known-good launcher separately. Use a dedicated release checkout containing the owner-reviewed 83-file implementation and supply its path and the offline Maven cache path before running these CMD commands. The approved V33 artifact must be built from that checkout.

```bat
set "RELEASE_ROOT=D:\path\to\approved-v33-release-checkout"
set "MAVEN_CACHE=D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind\Backend\target\phase30a-maven"
pushd "%RELEASE_ROOT%\Backend"
call mvn -o "-Dmaven.repo.local=%MAVEN_CACHE%" -DskipTests package
if errorlevel 1 exit /b 1
set "V33_JAR=%CD%\target\distribumind-backend-0.1.0.jar"
jar tf "%V33_JAR%" | findstr /C:"BOOT-INF/classes/db/migration/V33__delivery_capacity_verification.sql"
if errorlevel 1 exit /b 1
popd
```

Build the approved frontend from the same release checkout with npm.cmd run build after confirming the checkout has the project's prepared dependencies. Ensure its API origin targets the approved deployment. In each separate backend CMD, set V33_JAR to the same absolute approved JAR path before launching.

### Freeze, source guard and matching-version backup

```bat
cd /d "D:\Dev\My-WorkSpace\University\University-Projects\DistribuMind"
set "PGBIN=C:\Program Files\PostgreSQL\17\bin"
set "RO_SOURCE=-c default_transaction_read_only=on -c statement_timeout=60000 -c lock_timeout=5000"
set "BACKUP=%CD%\artifacts\backups\owner_cutover_v32_NEW_TIMESTAMP.dump"
if exist "%BACKUP%" exit /b 1
docker port distribumind-postgres 5432/tcp
docker exec -e PGPASSWORD -e "PGOPTIONS=%RO_SOURCE%" distribumind-postgres psql -XAt -w -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" -d distribumind -v ON_ERROR_STOP=1 -c "select current_database(),current_setting('transaction_read_only'),(select max(version::integer) from flyway_schema_history where success)"
```

Expected guard output is distribumind|on|32. Stop if the source, port, version or read-only state disagrees.

```bat
docker exec -e PGPASSWORD -e "PGOPTIONS=%RO_SOURCE%" distribumind-postgres pg_dump -w -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" -d distribumind -Fc --no-owner --no-acl --lock-wait-timeout=5000 > "%BACKUP%"
if errorlevel 1 exit /b 1
"%PGBIN%\pg_restore.exe" --list "%BACKUP%" > "%BACKUP%.toc"
if errorlevel 1 exit /b 1
certutil -hashfile "%BACKUP%" SHA256
set "PGPASSWORD="
```

Record the snapshot time and digest securely. Retain the pre-cutover V32 archive and test it before proceeding. Use the source's PostgreSQL 16 dumper as above, following the compatibility result from this rehearsal.

### Verify a new isolated restore before touching operational schema

Use a new path in ignored artifacts and an unused port, distinct from 5433 and existing test ports. initdb prompts for the new rehearsal password. Use the same rehearsal password when psql prompts. Keep the isolated instance bound to loopback.

```bat
set "REHEARSAL_ROOT=%CD%\artifacts\owner-rehearsal-NEW_TIMESTAMP"
if exist "%REHEARSAL_ROOT%" exit /b 1
mkdir "%REHEARSAL_ROOT%"
netstat -ano -p tcp | findstr /C:":55464"
"%PGBIN%\initdb.exe" -D "%REHEARSAL_ROOT%\postgres" -U owner_rehearsal -W --auth=scram-sha-256 --encoding=UTF8 --locale=C
if errorlevel 1 exit /b 1
start "Isolated Phase 3.0-A rehearsal" /min "%PGBIN%\postgres.exe" -D "%REHEARSAL_ROOT%\postgres" -h 127.0.0.1 -p 55464
"%PGBIN%\psql.exe" -X -h 127.0.0.1 -p 55464 -U owner_rehearsal -d postgres -c "select current_user,inet_server_port(),current_setting('data_directory')"
```

If netstat reports a listener, stop before initdb and select another unused port in every subsequent command. Verify owner_rehearsal, port 55464 and the new directory before continuing.

```bat
"%PGBIN%\createdb.exe" -h 127.0.0.1 -p 55464 -U owner_rehearsal --template=template0 dm_rehearsal
if errorlevel 1 exit /b 1
"%PGBIN%\pg_restore.exe" -h 127.0.0.1 -p 55464 -U owner_rehearsal -d dm_rehearsal --no-owner --no-acl --exit-on-error --single-transaction "%BACKUP%"
if errorlevel 1 exit /b 1
"%PGBIN%\psql.exe" -X -h 127.0.0.1 -p 55464 -U owner_rehearsal -d dm_rehearsal -c "select version,success from flyway_schema_history order by installed_rank desc limit 3"
```

Verify V32 and stop on any failure. In a separate CMD with the rehearsal password supplied securely as DB_PASSWORD, use the approved build to start the application against the isolated endpoint.

```bat
set "DB_URL=jdbc:postgresql://127.0.0.1:55464/dm_rehearsal"
set "DB_USERNAME=owner_rehearsal"
set "SERVER_ADDRESS=127.0.0.1"
set "SERVER_PORT=18864"
set "AI_SERVICE_BASE_URL=http://127.0.0.1:18865"
set "AI_SERVICE_TOKEN="
java -jar "%V33_JAR%"
```

From another CMD, verify health, Flyway and the read-only reconciliations. Save the SQL block from the handover under the rehearsal directory as diagnostics.sql before running it.

```bat
curl.exe --fail --show-error http://127.0.0.1:18864/actuator/health
"%PGBIN%\psql.exe" -X -h 127.0.0.1 -p 55464 -U owner_rehearsal -d dm_rehearsal -v ON_ERROR_STOP=1 -c "select version,success from flyway_schema_history order by installed_rank desc limit 3"
"%PGBIN%\psql.exe" -X -h 127.0.0.1 -p 55464 -U owner_rehearsal -d dm_rehearsal -v ON_ERROR_STOP=1 -f "%REHEARSAL_ROOT%\diagnostics.sql"
```

Require V33 success, UP health, preserved historical rows and owner review of diagnostic changes versus this report. Rehearse any intended warehouse or delivery setup with authorized fixture accounts on this isolated restore. Keep the operational database frozen until rollout and rollback decisions are signed off. Use Ctrl+C in the dedicated app console and pg_ctl with the verified rehearsal directory to stop only rehearsal services.

### Approved operational cutover and rollback

After the owner explicitly approves operational migration, start the approved V33 backend from the controlled deployment console with the actual protected DB_USERNAME/DB_PASSWORD/JWT_SECRET settings and the following confirmed database address. Keep access restricted to preflight and authorized setup until reconciliation is approved. Use the deployment's normal listener settings and verified frontend build. No live external provider is needed for acceptance.

```bat
set "DB_URL=jdbc:postgresql://127.0.0.1:5433/distribumind"
set "SERVER_PORT=8080"
java -jar "%V33_JAR%"
```

From a separate authorized CMD, verify Flyway V33 and a healthy backend. Save the handover SQL as diagnostics.sql in the private backup directory. Set PGPASSWORD securely for these read-only checks.

```bat
curl.exe --fail --show-error http://127.0.0.1:8080/actuator/health
docker exec -e PGPASSWORD -e "PGOPTIONS=%RO_SOURCE%" distribumind-postgres psql -XAt -w -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" -d distribumind -v ON_ERROR_STOP=1 -c "select current_database(),version,success from flyway_schema_history order by installed_rank desc limit 3"
docker exec -i -e PGPASSWORD -e "PGOPTIONS=%RO_SOURCE%" distribumind-postgres psql -X -w -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" -d distribumind -v ON_ERROR_STOP=1 < "artifacts\backups\diagnostics.sql"
set "PGPASSWORD="
```

Compare cutover asset identity and flags before exposing users. Perform the owner UI sequence and explicitly sign off which sites and workflows can operate. Exercise sample writes in the rehearsal. Operational writes require separate approval.

Rollback before any post-cutover business writes: stop V33 and keep the migrated database intact. Restore the frozen V32 backup into a new, owner-approved database at the verified server, validate the restored Flyway history and counts, then point the preserved V32 deployment at that new database. Confirm its service role owns or can access the restored schema. The following CMD example uses a unique rollback database through the already verified container and the approved recovery role. Load PGPASSWORD temporarily from the secure recovery credentials.

```bat
set "ROLLBACK_DB=distribumind_v32_rollback_NEW_TIMESTAMP"
docker exec -e PGPASSWORD distribumind-postgres createdb -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" --template=template0 "%ROLLBACK_DB%"
if errorlevel 1 exit /b 1
docker exec -i -e PGPASSWORD distribumind-postgres pg_restore -w -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" -d "%ROLLBACK_DB%" --no-owner --no-acl --exit-on-error --single-transaction < "%BACKUP%"
if errorlevel 1 exit /b 1
docker exec -e PGPASSWORD distribumind-postgres psql -X -w -h 127.0.0.1 -p 5432 -U "%DB_USERNAME%" -d "%ROLLBACK_DB%" -v ON_ERROR_STOP=1 -c "select current_database(),version,success from flyway_schema_history order by installed_rank desc limit 3"
set "PGPASSWORD="
```

Require the new database name and successful V32 history. Point the retained V32 launcher at jdbc:postgresql://127.0.0.1:5433/%ROLLBACK_DB%, verify health and known historical records, and resume access only after the owner signs off recovery. After any post-cutover business writes, freeze both paths and reconcile the new transactions with the owner before choosing forward recovery or restoring service from the backup. Restoring the cutover archive alone would omit those writes. Keep both databases and their evidence intact.

## Rollback correction and matching-major verification

The [final execution runbook](DISTRIBUMIND_PHASE3_0A_FINAL_EXECUTION.md) supersedes this document's earlier V32 launcher assumption. The old local JAR is V30. The owner completed the later frozen backup and successful PostgreSQL 17 rehearsal using cutover-20261209-2010. A reconstructed V32 recovery pair was verified against that same backup on PostgreSQL 16.16. A separate PostgreSQL 16.16 restore also verified the preserved V33 release. Both preserved 53 application table fingerprints. The owner must explicitly accept the recovery hold on new dispatch and authorize cutover. The earlier readiness assessment remains historical evidence.
