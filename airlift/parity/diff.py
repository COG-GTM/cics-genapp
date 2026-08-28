#!/usr/bin/env python3
"""Field-by-field diff scaffold; the right side is intentionally pluggable."""

from __future__ import annotations

import argparse
from decimal import Decimal
from pathlib import Path


def parse(path: Path) -> list[dict[str, str]]:
    rows = []
    for line in path.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if not parts:
            continue
        if parts[0] == "RESULT" and len(parts) >= 5:
            rows.append({"field": "return-code", "value": parts[2], "key": parts[1]})
            rows.append({"field": "policy-number", "value": str(Decimal(parts[3])), "key": parts[1]})
            rows.append({"field": "abend", "value": parts[4], "key": parts[1]})
        elif parts[0] == "SQL" and len(parts) >= 4:
            rows.append({"field": f"sql:{parts[2]}", "value": str(Decimal(parts[3])), "key": parts[1]})
        elif parts[0] == "BIND" and len(parts) >= 4:
            _, separator, value = parts[3].partition("=")
            if not separator:
                raise ValueError(f"malformed BIND row: {line}")
            rows.append({"field": f"bind:{parts[2]}", "value": value, "key": parts[1]})
    return rows


def compare(left: list[dict[str, str]], right: list[dict[str, str]]) -> int:
    lmap = {(x["key"], x["field"]): x["value"] for x in left}
    rmap = {(x["key"], x["field"]): x["value"] for x in right}
    fields = sorted(set(lmap) | set(rmap))
    mismatches: dict[tuple[str, str], tuple[str, str]] = {}
    for key in fields:
        if lmap.get(key) != rmap.get(key):
            mismatches[key] = (lmap.get(key, "<missing>"), rmap.get(key, "<missing>"))
    trap_counts = {"T1": 0, "T2": 0, "T3": 0, "T4": 0, "unclassified": 0}
    for (fixture, field), (a, b) in sorted(mismatches.items()):
        trap = trap_for(field)
        trap_counts[trap] += 1
        print(f"{fixture}/{field} [{trap}]: {display(a)} != {display(b)}")
    print("mismatches by trap:")
    for trap in ("T1", "T2", "T3", "T4", "unclassified"):
        print(f"{trap}={trap_counts[trap]}")
    print(f"total mismatches={len(mismatches)}")
    matched = len(fields) - len(mismatches)
    print(f"{matched}/{len(fields)} fields at parity")
    return 0 if not mismatches else 1


def trap_for(field: str) -> str:
    if field in {"bind:POLICY.CUSTOMERNUMBER", "bind:POLICY.BROKERID"}:
        return "T1"
    if field == "bind:ENDOWMENT.PADDINGDATA":
        return "T2"
    if field in {
        "bind:POLICY.BROKERSREFERENCE",
        "bind:MOTOR.MAKE",
        "bind:MOTOR.MODEL",
        "bind:MOTOR.REGNUMBER",
        "bind:MOTOR.COLOUR",
    }:
        return "T3"
    if field in {"return-code"}:
        return "T4"
    return "unclassified"


def display(value: str) -> str:
    if len(value) <= 180:
        return value
    return f"{value[:160]}...<{len(value)} chars>"


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("left", type=Path)
    parser.add_argument("right", type=Path, nargs="?")
    parser.add_argument("--self-check", action="store_true")
    args = parser.parse_args()
    if args.self_check:
        if args.right is not None:
            parser.error("--self-check cannot be combined with a right-hand file")
        right = args.left
    elif args.right is None:
        parser.error("a right-hand file is required (or use --self-check)")
    else:
        right = args.right
    raise SystemExit(compare(parse(args.left), parse(right)))


if __name__ == "__main__":
    main()
