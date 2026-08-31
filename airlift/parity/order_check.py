#!/usr/bin/env python3
"""Confirm that fixture order does not change observable results."""

from __future__ import annotations

import os
import subprocess
from pathlib import Path


BUILD = Path(__file__).resolve().parent / "build"
FIXTURES = BUILD / "airlift-fixtures.dat"


def run(label: str, records: list[str]) -> list[str]:
    work = BUILD / f"order-{label}"
    work.mkdir(parents=True, exist_ok=True)
    (work / "airlift-fixtures.dat").write_text("".join(records), encoding="ascii")
    output = work / "output.tsv"
    environment = {**os.environ, "AIRLIFT_OUTPUT": str(output)}
    subprocess.run([str(BUILD / "airdrv")], cwd=work, env=environment, check=True)
    rows = []
    for line in output.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if len(parts) > 1:
            parts[1] = ""
        if parts[0] == "RESULT" and len(parts) > 3:
            parts[3] = ""
        if parts[0] == "BIND" and len(parts) > 2 and parts[2].endswith(".POLICYNUMBER"):
            parts[3] = parts[3].split("=", 1)[0] + "="
        rows.append("\t".join(parts))
    return sorted(rows)


def main() -> None:
    records = FIXTURES.read_text(encoding="ascii").splitlines(keepends=True)
    if run("forward", records) != run("reverse", list(reversed(records))):
        raise SystemExit("fixture order changed observable results")
    print("fixture order regression passed")


if __name__ == "__main__":
    main()
