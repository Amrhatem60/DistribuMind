"""Run the full backend suite on a new loopback PostgreSQL 16 cluster."""
import os
from pathlib import Path
import shutil
import socket
import subprocess
from uuid import uuid4

import transfer_smoke as support


def main():
    support.DB = support.ROLE = "phase30b_b3_regression"
    support.DB_PORT = 55474
    with socket.socket() as listener:
        listener.bind(("127.0.0.1",support.DB_PORT))
    native = Path(os.environ["B3_NATIVE_PG_BIN"]).resolve(strict=True)
    client = Path(os.environ["B3_NATIVE_PG_CLIENT_BIN"]).resolve(strict=True)
    root = support.ROOT
    run = root/"artifacts"/os.environ.get("B3_ARTIFACT_PHASE","phase30b-b3")/("regression-"+uuid4().hex[:10])
    run.mkdir(parents=True)
    snapshot = root/"artifacts/phase30a-final-acceptance/20261209T185211Z-101aba/configured-v33.dump"
    baseline = root/"artifacts/phase30b-b0/configured-v33/reconciliation.jsonl"
    assert snapshot.is_file() and baseline.is_file()
    data, process = support.native_cluster(native,client,run)
    try:
        command = [shutil.which("mvn.cmd"), "-o", f"-Dmaven.repo.local={os.environ['B3_MAVEN_REPO']}",
                   f"-Db1.snapshot={snapshot}", f"-Db1.baseline={baseline}", "package" if os.environ.get("B3_BUILD_RELEASE")=="1" else "test"]
        if filter_name := os.environ.get("B3_TEST_FILTER"):
            command.insert(-1, f"-Dtest={filter_name}")
        env = os.environ | {"B3_TEST_PGDATA": str(data)}
        with (run/"maven.log").open("wb") as log:
            result = subprocess.run(command,cwd=root/"Backend",env=env,stdout=log,stderr=subprocess.STDOUT,timeout=420)
        return result.returncode
    finally:
        support.native_command(native,"pg_ctl","stop","-D",str(data),"-m","fast","-w","-t","20")
        process.wait(timeout=10)
        print("Evidence:",run)


if __name__=="__main__":
    raise SystemExit(main())
