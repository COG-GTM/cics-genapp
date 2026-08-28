#!/usr/bin/env python3
"""Small, deliberately scoped preprocessor for the Airlift COBOL slice."""

from __future__ import annotations

import argparse
import re
from pathlib import Path


STUBS = {"LGAPVS01", "LGACVS01", "LGACDB02", "LGSTSQ"}


def copybooks(text: str, source: Path) -> str:
    text = re.sub(
        r"(?ims)^[ \t]*EXEC\s+SQL\s+INCLUDE\s+SQLCA\s+END-EXEC\.?",
        "       01 SQLCA.\n"
        "          03 SQLCODE PIC S9(9) COMP.\n",
        text,
    )
    for name in ("LGCMAREA", "LGPOLICY"):
        body = (source / f"{name.lower()}.cpy").read_text(encoding="utf-8")
        text = re.sub(
            rf"(?ims)^[ \t]*EXEC\s+SQL\s+INCLUDE\s+{name}\s+END-EXEC\.?",
            body,
            text,
        )
        text = re.sub(rf"(?im)^[ \t]*COPY\s+{name}\s*\.?", body, text)
    return text


def declarations(text: str) -> dict[str, tuple[str, int]]:
    result: dict[str, tuple[str, int]] = {}
    pattern = re.compile(
        r"(?im)^[ \t]+\d+\s+([A-Z0-9-]+).*?\bPIC\s+([+S-]?)([9XV])"
        r"(?:\((\d+)\))?(?:\s+(?:USAGE\s+)?(COMP(?:-\d+)?|DISPLAY))?"
    )
    for match in pattern.finditer(text):
        name = match.group(1).upper()
        category = match.group(3).upper()
        digits = int(match.group(4) or "1")
        usage = (match.group(5) or "DISPLAY").upper()
        if usage.startswith("COMP"):
            width = 2 if digits <= 4 else 4 if digits <= 9 else 8
            kind = "I"
        elif category == "X":
            width, kind = digits, "X"
        elif category in {"9", "S", "V"}:
            width, kind = digits, "X"
        else:
            raise ValueError(f"cannot resolve declaration for {name}")
        result.setdefault(name, (kind, width))
    return result


def split_csv(value: str) -> list[str]:
    return [part.strip() for part in value.split(",") if part.strip()]


def host_metadata(host: str, fields: dict[str, tuple[str, int]]) -> tuple[str, int]:
    host = host.upper().replace(":", "")
    if host == "WS-VARY-FIELD":
        if "WS-VARY-CHAR" not in fields:
            raise ValueError("cannot resolve varchar storage for WS-VARY-FIELD")
        return "V", fields["WS-VARY-CHAR"][1]
    if host not in fields:
        raise ValueError(f"cannot resolve SQL host variable {host}")
    return fields[host]


def sql_call(table: str, column: str, kind: str, width: int, value: str) -> str:
    return "\n".join((
        "           CALL 'SQLPUT' USING",
        f"      -        '{table}' '{column}' '{kind}' '{width}'",
        f"      -        {value}",
    ))


def sql_insert(match: re.Match[str], fields: dict[str, tuple[str, int]]) -> str:
    table = match.group(1).upper()
    cols = split_csv(match.group(2))
    values = split_csv(re.sub(r"\s+", " ", match.group(3)).strip())
    if not re.fullmatch(r"[A-Z0-9_-]+", table) or not cols:
        raise ValueError(f"cannot resolve SQL table {table}")
    if len(cols) != len(values):
        raise ValueError(f"SQL column/value count mismatch for {table}")
    lines = []
    for column, value in zip(cols, values):
        column = column.upper()
        if not re.fullmatch(r"[A-Z0-9_-]+", column):
            raise ValueError(f"cannot resolve SQL column {column}")
        value = value.strip()
        if value.upper() == "DEFAULT":
            lines.append(sql_call(table, column, "D", 0, "'DEFAULT'"))
        elif value.upper() == "CURRENT TIMESTAMP":
            lines.append(sql_call(table, column, "T", 0, "'CURRENT'"))
        else:
            host = value.lstrip(":").upper()
            kind, width = host_metadata(host, fields)
            lines.append(sql_call(table, column, kind, width, host))
    lines.append(f"           CALL 'SQLEXEC' USING '{table}' SQLCODE")
    return "\n".join(lines)


def preprocess(text: str, source: Path, driver: bool = False) -> str:
    text = re.sub(r"(?im)^[ \t]*PROCESS SQL[ \t]*\.?[ \t]*$", "", text)
    text = copybooks(text, source)
    fields = declarations(text)
    text = re.sub(
        r"(?ims)^[ \t]*EXEC\s+SQL\s+INSERT\s+INTO\s+([A-Z0-9_-]+)\s*"
        r"\(\s*(.*?)\s*\)\s*VALUES\s*\(\s*(.*?)\s*\)\s*END-EXEC",
        lambda match: sql_insert(match, fields),
        text,
    )
    text = re.sub(
        r"(?is)EXEC\s+SQL\s+SET\s+:([A-Z0-9_-]+)\s*=\s*IDENTITY_VAL_LOCAL\(\s*\)\s*END-EXEC",
        lambda m: f"CALL 'SQLIDENTITY' USING {m.group(1).upper()}",
        text,
    )
    text = re.sub(
        r"(?is)EXEC\s+SQL\s+SELECT\s+LASTCHANGED\s+INTO\s+:([A-Z0-9_-]+).*?END-EXEC",
        lambda m: f"CALL 'SQLTIMESTAMP' USING {m.group(1).upper()}",
        text,
    )
    def link(match: re.Match[str]) -> str:
        target = (match.group(1) or match.group(2)).upper()
        if target in STUBS:
            return f"CALL '{target}'"
        return "CALL '" + target + "' USING DFHCOMMAREA"
    text = re.sub(
        r"(?is)EXEC\s+CICS\s+LINK\s+PROGRAM\s*\(\s*(?:'([^']+)'|([A-Z0-9_-]+))\s*\)"
        r".*?END-EXEC",
        link,
        text,
    )
    text = re.sub(
        r"(?is)EXEC\s+CICS\s+ABEND\s+ABCODE\s*\(\s*'([^']+)'\s*\).*?END-EXEC",
        lambda m: f"CALL 'CICSABEND' USING '{m.group(1)}'\n"
                  "           GOBACK",
        text,
    )
    text = re.sub(r"(?is)EXEC\s+CICS\s+RETURN\s+END-EXEC", "GOBACK", text)
    text = re.sub(
        r"(?is)EXEC\s+CICS\s+ASKTIME\s+ABSTIME\s*\(\s*([A-Z0-9_-]+)\s*\)\s*END-EXEC",
        lambda m: f"CALL 'CICSASKTIME' USING {m.group(1).upper()}",
        text,
    )
    text = re.sub(
        r"(?is)EXEC\s+CICS\s+FORMATTIME\s+ABSTIME\s*\(\s*([A-Z0-9_-]+)\s*\)"
        r"\s+MMDDYYYY\s*\(\s*([A-Z0-9_-]+)\s*\)\s+TIME\s*\(\s*([A-Z0-9_-]+)\s*\)\s*END-EXEC",
        lambda m: f"CALL 'CICSFORMATTIME' USING {m.group(1).upper()} {m.group(2).upper()} {m.group(3).upper()}",
        text,
    )
    text = re.sub(
        r"(?is)EXEC\s+CICS\s+GET\s+COUNTER\s*\(\s*([A-Z0-9_-]+)\s*\)\s*"
        r"POOL\s*\(\s*([A-Z0-9_-]+)\s*\)\s*VALUE\s*\(\s*([A-Z0-9_-]+)\s*\)\s*"
        r"RESP\s*\(\s*([A-Z0-9_-]+)\s*\).*?END-EXEC",
        lambda m: f"CALL 'CGET' USING {m.group(1).upper()} {m.group(2).upper()} "
                  f"{m.group(3).upper()} {m.group(4).upper()}",
        text,
    )
    text = re.sub(
        r"(?im)^[ \t]*CALL\s+'(?:LGAPVS01|LGACVS01|LGACDB02|LGSTSQ)'"
        r"(?:[ \t]+USING[^\r\n.]*)?[ \t]*\.?",
        "           CONTINUE",
        text,
    )
    text = re.sub(r"\bDFHRESP\s*\(\s*NORMAL\s*\)", "0", text, flags=re.I)
    if not driver:
        text = re.sub(
            r"(?im)^(\s*PROGRAM-ID\.\s+[A-Z0-9_-]+)\s*\.\s*$",
            r"\1 IS INITIAL.",
            text,
            count=1,
        )
        eib_block = (
            "       01 DFHEIBLK IS EXTERNAL.\n"
            "          03 EIBCALEN PIC S9(4) COMP.\n"
            "          03 EIBTRNID PIC X(4).\n"
            "          03 EIBTRMID PIC X(4).\n"
            "          03 EIBTASKN PIC S9(7) COMP.\n"
        )
        text = re.sub(
            r"(?im)^([ \t]*)WORKING-STORAGE SECTION\.\s*$",
            r"\1WORKING-STORAGE SECTION.\n" + eib_block,
            text,
            count=1,
        )
        text = re.sub(
            r"(?i)PROCEDURE DIVISION\.",
            "PROCEDURE DIVISION USING DFHCOMMAREA.",
            text,
            count=1,
        )
    return text


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--base-src", type=Path, required=True)
    parser.add_argument("--driver", action="store_true")
    args = parser.parse_args()
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        preprocess(args.source.read_text(encoding="utf-8"), args.base_src, args.driver),
        encoding="utf-8",
    )


if __name__ == "__main__":
    main()
