"""Package from a fresh source copy against the guarded B3 native database harness."""

import os
from pathlib import Path
import shutil
import socket
import subprocess
import sys
from uuid import uuid4

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "verification/phase30b"))
import transfer_smoke as support


def main():
    support.DB = support.ROLE = "phase30b_b3_regression"
    support.DB_PORT = 55474
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", support.DB_PORT))
    artifacts = ROOT / "artifacts/phase30c"
    run = artifacts / ("regression-" + uuid4().hex[:10])
    backend = run / "backend"
    shutil.copytree(ROOT / "Backend/src", backend / "src")
    shutil.copy2(ROOT / "Backend/pom.xml", backend)
    native = ROOT / "artifacts/phase30b-b2/portable-pg16/zonky-runtime/bin"
    client = ROOT / "artifacts/phase30b-b2/portable-pg16/unpacked/pgsql/bin"
    snapshot = ROOT / "artifacts/phase30a-final-acceptance/20261209T185211Z-101aba/configured-v33.dump"
    baseline = ROOT / "artifacts/phase30b-b0/configured-v33/reconciliation.jsonl"
    print("Evidence:", run, flush=True)
    cluster, process = support.native_cluster(native, client, run)
    try:
        env = os.environ | {"B3_TEST_PGDATA": str(cluster), "B3_NATIVE_PG_CLIENT_BIN": str(client)}
        args = [shutil.which("mvn.cmd"), "-o", f"-Dmaven.repo.local={artifacts / 'maven-repository'}",
                f"-Db1.snapshot={snapshot}", f"-Db1.baseline={baseline}", "package"]
        with (run / "maven.log").open("wb") as log:
            result = subprocess.run(args, cwd=backend, env=env, stdout=log, stderr=subprocess.STDOUT, timeout=480)
        package = backend / "target/distribumind-backend-0.1.0.jar"
        if result.returncode == 0:
            (artifacts / "candidate-package.txt").write_text(str(package) + chr(10), encoding="utf-8")
        return result.returncode
    finally:
        support.native_command(native, "pg_ctl", "stop", "-D", str(cluster), "-m", "fast", "-w", "-t", "20")
        process.wait(timeout=10)


if __name__ == "__main__":
    raise SystemExit(main())
