#!/usr/bin/env python3
"""Field-by-field diff scaffold; the right side is intentionally pluggable."""

from __future__ import annotations

import argparse
from decimal import Decimal
from pathlib import Path


def parse(path: Path) -> list[dict[str, str]]:
    rows = []
    occurrences: dict[tuple[str, str], int] = {}

    def add(field: str, value: str, fixture: str) -> None:
        logical_key = (fixture, field)
        occurrence = occurrences.get(logical_key, 0) + 1
        occurrences[logical_key] = occurrence
        key = fixture if occurrence == 1 else f"{fixture}#{occurrence}"
        rows.append({"field": field, "value": value, "key": key})

    for line in path.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if not parts:
            continue
        if parts[0] == "RESULT" and len(parts) >= 5:
            add("return-code", parts[2], parts[1])
            add("policy-number", str(Decimal(parts[3])), parts[1])
            add("abend", parts[4], parts[1])
        elif parts[0] == "SQL" and len(parts) >= 4:
            add(f"sql:{parts[2]}", str(Decimal(parts[3])), parts[1])
        elif parts[0] == "BIND" and len(parts) >= 4:
            _, separator, value = parts[3].partition("=")
            if not separator:
                raise ValueError(f"malformed BIND row: {line}")
            add(f"bind:{parts[2]}", value, parts[1])
    return rows


def mismatches(left: list[dict[str, str]], right: list[dict[str, str]]) -> tuple[list[tuple[str, str]], dict[tuple[str, str], tuple[str, str]]]:
    lmap = {(x["key"], x["field"]): x["value"] for x in left}
    rmap = {(x["key"], x["field"]): x["value"] for x in right}
    fields = sorted(set(lmap) | set(rmap))
    mismatches: dict[tuple[str, str], tuple[str, str]] = {}
    for key in fields:
        if lmap.get(key) != rmap.get(key):
            mismatches[key] = (lmap.get(key, "<missing>"), rmap.get(key, "<missing>"))
    return fields, mismatches


def compare(left: list[dict[str, str]], right: list[dict[str, str]]) -> int:
    fields, mismatch_map = mismatches(left, right)
    for (fixture, field), (a, b) in sorted(mismatch_map.items()):
        print(f"{fixture}/{field}: {display(a)} != {display(b)}")
    print(f"total mismatches={len(mismatch_map)}")
    matched = len(fields) - len(mismatch_map)
    print(f"{matched}/{len(fields)} fields at parity")
    return 0 if not mismatch_map else 1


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
