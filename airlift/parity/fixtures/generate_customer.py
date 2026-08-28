#!/usr/bin/env python3
"""Create deterministic customer-add fixtures for the reference harness."""

from __future__ import annotations

from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "parity" / "build" / "customer-fixtures.dat"
TOTAL = 32500


def field(value: object, width: int, numeric: bool = False) -> str:
    text = str(value)
    if len(text) > width or (numeric and not text.isdigit()):
        raise ValueError(f"{text!r} does not fit field width {width}")
    return text.zfill(width) if numeric else text.ljust(width)


def record(length: int, index: int) -> str:
    image = [" "] * TOTAL

    def put(offset: int, value: object, width: int, numeric: bool = False) -> None:
        image[offset - 1:offset - 1 + width] = field(value, width, numeric)

    put(1, "02ACUS", 6)
    put(7, "00", 2)
    put(9, 0, 10, True)
    put(19, f"First{index}", 10)
    put(29, f"Last{index}", 20)
    put(49, f"19{90 + index % 10:02d}-01-{index % 27 + 1:02d}", 10)
    put(59, f"House {index}", 20)
    put(79, str(index + 1), 4)
    put(83, f"AB{index % 90:02d}CD", 8)
    put(94, f"+441234{index:06d}", 20)
    put(114, f"0207000{index:05d}", 20)
    put(134, f"user{index}@example.test", 100)
    return f"{length:05d}{''.join(image)}\n"


def main() -> None:
    records = [record(90, index) for index in range(20)]
    records.extend((record(0, 20), record(27, 21)))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("".join(records), encoding="ascii")
    print(f"generated {len(records)} customer fixtures at {OUT}")


if __name__ == "__main__":
    main()
