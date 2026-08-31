#!/usr/bin/env python3
"""Create deterministic fixed-width ASCII records for the COBOL driver."""

from __future__ import annotations

import random
from pathlib import Path

random.seed(417)
ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "parity" / "build" / "airlift-fixtures.dat"
TOTAL = 32500


def field(value: object, width: int, numeric: bool = False) -> str:
    text = str(value)
    if numeric:
        if not text.isdigit() or len(text) > width:
            raise ValueError(f"{text!r} does not fit numeric field of width {width}")
        return text.zfill(width)
    if len(text) > width:
        raise ValueError(f"{text!r} does not fit character field of width {width}")
    return text.ljust(width)


def record(
    kind: str,
    length: int,
    customer: int,
    broker: int,
    padding: int = 0,
    issue_date: str = "2024-01-01",
    expiry_date: str = "2025-01-01",
) -> str:
    image = [" "] * TOTAL
    def put(offset: int, value: object, width: int, numeric: bool = False) -> None:
        image[offset - 1:offset - 1 + width] = field(value, width, numeric)
    put(1, kind, 6)
    put(7, "00", 2)
    put(9, customer, 10, True)
    put(19, "0000000000", 10, True)
    put(29, issue_date, 10)
    put(39, expiry_date, 10)
    put(49, "2024-01-01-00.00.00.000000", 26)
    put(75, broker, 10, True)
    broker_digits = str(broker % 1_000_000_000).zfill(9)
    put(85, ("R " + broker_digits[-8:]) if broker % 2 else "R" + broker_digits, 10)
    put(95, 123456, 6, True)
    if kind == "01AMOT":
        put(101, "COG " + str(customer), 15); put(116, "Legacy Sedan", 15)
        put(131, 45000, 6, True); put(137, "A 12  B", 7)
        put(144, "Blue", 8); put(152, 1998, 4, True); put(156, "2019-01-01", 10)
        put(166, 5000, 6, True); put(172, 2, 6, True)
    elif kind == "01AEND":
        put(101, "Y", 1); put(102, "N", 1); put(103, "Y", 1)
        put(104, "F" + str(customer % 1_000_000_000).zfill(9), 10); put(114, 20, 2, True)
        put(116, 250000, 6, True); put(122, "Assured " + str(customer), 31)
        put(153, "P" * padding, padding)
    elif kind == "01AHOU":
        put(101, "Townhouse", 15); put(116, 3, 3, True); put(119, 37500000, 8, True)
        put(127, "Main House", 20); put(147, "12A", 4); put(151, "AB 12CD", 8)
    else:
        put(101, "Address " + str(customer), 255); put(356, "PC1 2AB", 8)
        put(364, "51.5000", 11); put(375, "-0.1200", 11)
        put(386, "Customer " + str(customer), 255); put(641, "Retail", 255)
        for off, val, width in ((896, 12, 4), (900, 120000, 8), (908, 7, 4),
                                (912, 80000, 8), (920, 9, 4), (924, 50000, 8),
                                (932, 5, 4), (936, 40000, 8), (944, 1, 4)):
            put(off, val, width, True)
    return f"{length:05d}{''.join(image)}\n"


def main() -> None:
    records = []
    kinds = ["01AMOT"] * 180 + ["01AEND"] * 45 + ["01AHOU"] * 40 + ["01ACOM"] * 35
    padding = [0, 1, 2, 100, 3900]
    for i, kind in enumerate(kinds):
        customer = 100000001 + (i % 100)
        broker = 200000001 + (i % 100)
        if i in {len(kinds) - 1, len(kinds) - 2}:
            customer = 1234567890
            broker = 1987654321
        if i % 37 == 0:
            customer = 9999999999
        length = {"01AMOT": 28 + 137, "01AEND": 28 + 124,
                  "01AHOU": 28 + 130, "01ACOM": 28 + 1174}[kind]
        if kind == "01AEND":
            extra = padding[i % len(padding)]
            length += extra
        issue_date = f"{2024 + i // 12:04d}-{i % 12 + 1:02d}-{i % 27 + 1:02d}"
        expiry_date = f"{2025 + i // 12:04d}-{i % 12 + 1:02d}-{i % 27 + 1:02d}"
        records.append(
            record(
                kind,
                length,
                customer,
                broker,
                padding[i % len(padding)] if kind == "01AEND" else 0,
                issue_date,
                expiry_date,
            )
        )
    negatives = [
        ("01AMOT", 0), ("01AMOT", 27), ("01AMOT", 28), ("01AMOT", 28 + 136),
        ("01AEND", 28 + 123), ("01AHOU", 28 + 129), ("01ACOM", 28 + 1173),
        ("01AXXX", 28),
        ("01AXXX", 165),
    ]
    for kind, length in negatives:
        records.append(record(kind, length, 100000001, 200000001))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("".join(records), encoding="ascii")
    print(f"generated {len(records)} fixtures at {OUT}")


if __name__ == "__main__":
    main()
