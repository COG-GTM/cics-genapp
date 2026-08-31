#!/usr/bin/env python3
"""Present auditable trap attribution separately from the neutral diff."""

from __future__ import annotations

import argparse
import json
from pathlib import Path

from diff import display, mismatches, parse


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("left", type=Path)
    parser.add_argument("right", type=Path)
    parser.add_argument("--manifest", type=Path, required=True)
    args = parser.parse_args()

    manifest = json.loads(args.manifest.read_text(encoding="utf-8"))
    field_to_trap: dict[str, str] = {}
    for trap, details in manifest.items():
        for field in details["fields"]:
            if field in field_to_trap:
                raise SystemExit(f"trap manifest field is duplicated: {field}")
            field_to_trap[field] = trap

    _, mismatch_map = mismatches(parse(args.left), parse(args.right))
    counts = {trap: 0 for trap in manifest}
    counts["unclassified"] = 0
    unclassified = []
    for (fixture, field), (left, right) in sorted(mismatch_map.items()):
        trap = field_to_trap.get(field, "unclassified")
        counts[trap] += 1
        if trap == "unclassified":
            unclassified.append((fixture, field, left, right))

    print("mismatches by trap:")
    for trap, details in manifest.items():
        print(f"{trap}={counts[trap]} ({details['citation']})")
    print(f"unclassified={counts['unclassified']}")
    for fixture, field, left, right in unclassified:
        print(f"UNCLASSIFIED {fixture}/{field}: {display(left)} != {display(right)}")
    for trap, details in manifest.items():
        if counts[trap] == 0:
            print(f"expected {trap} mismatch was not observed: {details['citation']}")
    return_code = 1 if counts["unclassified"] or any(counts[t] == 0 for t in manifest) else 0
    raise SystemExit(return_code)


if __name__ == "__main__":
    main()
