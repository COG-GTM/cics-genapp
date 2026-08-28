#!/usr/bin/env python3
"""Small, deliberately scoped preprocessor for the Airlift COBOL slice."""

from __future__ import annotations

import argparse
import re
from pathlib import Path


STUBS = {"LGAPVS01", "LGACVS01", "LGACDB02", "LGSTSQ"}
TABLE_CODES = {
    "POLICY": "P", "ENDOWMENT": "E", "HOUSE": "H", "MOTOR": "M",
    "COMMERCIAL": "C", "CUSTOMER": "U",
}
COLUMN_CODES = {
    "POLICYNUMBER": "PN", "CUSTOMERNUMBER": "CN", "ISSUEDATE": "ID", "EXPIRYDATE": "XD",
    "POLICYTYPE": "PT", "LASTCHANGED": "LC", "BROKERID": "BR", "BROKERSREFERENCE": "RR",
    "PAYMENT": "PY", "WITHPROFITS": "WP", "EQUITIES": "EQ", "MANAGEDFUND": "MF",
    "FUNDNAME": "FN", "TERM": "TM", "SUMASSURED": "SA", "LIFEASSURED": "LA",
    "PADDINGDATA": "PD", "PROPERTYTYPE": "PT", "BEDROOMS": "BD", "VALUE": "VA",
    "HOUSENAME": "HN", "HOUSENUMBER": "HM", "POSTCODE": "PC", "MAKE": "MK",
    "MODEL": "MD", "REGNUMBER": "RN", "COLOUR": "CO", "CC": "CC", "MANUFACTURED": "MN",
    "PREMIUM": "PM", "ACCIDENTS": "AC", "YEAROFMANUFACTURE": "YM", "ADDRESS": "AD",
    "LATITUDE": "LT", "LONGITUDE": "LG", "CUSTOMER": "CU", "PROPTYPE": "PR", "FIREPERIL": "FP",
    "FIREPREMIUM": "FR", "CRIMEPERIL": "CP", "CRIMEPREMIUM": "CR", "FLOODPERIL": "DP",
    "FLOODPREMIUM": "DR", "WEATHERPERIL": "TP", "WEATHERPREMIUM": "TR",
    "STATUS": "ST", "REJECTREASON": "RJ", "REQUESTDATE": "QD", "STARTDATE": "SD",
    "RENEWALDATE": "ND", "ZIPCODE": "ZP", "LATITUDEN": "LN", "LONGITUDEW": "LW",
    "PROPERTYTYPE": "PR", "REJECTIONREASON": "RJ",
    "FIRSTNAME": "F1", "LASTNAME": "F2", "DATEOFBIRTH": "DB",
    "PHONEMOBILE": "PM", "PHONEHOME": "PH", "EMAILADDRESS": "EA",
}
NUMERIC = {
    "DB2-CUSTOMERNUM-INT", "DB2-BROKERID-INT", "DB2-PAYMENT-INT",
    "DB2-E-TERM-SINT", "DB2-E-SUMASSURED-INT", "DB2-H-BEDROOMS-SINT",
    "DB2-H-VALUE-INT", "DB2-M-VALUE-INT", "DB2-M-CC-SINT",
    "DB2-M-PREMIUM-INT", "DB2-M-ACCIDENTS-INT", "DB2-B-FIREPERIL-INT",
    "DB2-B-FIREPREMIUM-INT", "DB2-B-CRIMEPERIL-INT", "DB2-B-CRIMEPREMIUM-INT",
    "DB2-B-FLOODPERIL-INT", "DB2-B-FLOODPREMIUM-INT", "DB2-B-WEATHERPERIL-INT",
    "DB2-B-WEATHERPREMIUM-INT", "DB2-B-STATUS-INT", "DB2-POLICYNUM-INT",
    "DB2-C-POLICYNUM-INT",
    "DB2-C-NUM-INT", "DB2-C-PAID-INT", "DB2-C-VALUE-INT",
    "CA-PAYMENT", "CA-E-TERM", "CA-E-SUM-ASSURED", "CA-H-BEDROOMS",
    "CA-H-VALUE", "CA-M-VALUE", "CA-M-CC", "CA-M-PREMIUM", "CA-M-ACCIDENTS",
    "CA-B-FIREPERIL", "CA-B-FIREPREMIUM", "CA-B-CRIMEPERIL",
    "CA-B-CRIMEPREMIUM", "CA-B-FLOODPERIL", "CA-B-FLOODPREMIUM",
    "CA-B-WEATHERPERIL", "CA-B-WEATHERPREMIUM", "CA-B-STATUS",
}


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


def split_csv(value: str) -> list[str]:
    return [part.strip() for part in value.split(",") if part.strip()]


def tag(host: str) -> str:
    host = host.upper().replace(":", "")
    if host in NUMERIC:
        return "I"
    if host == "WS-VARY-FIELD":
        return "V"
    return "X"


def sql_insert(match: re.Match[str]) -> str:
    table = match.group(1).upper()
    cols = split_csv(match.group(2))
    values = split_csv(re.sub(r"\s+", " ", match.group(3)).strip())
    lines = []
    for column, value in zip(cols, values):
        column = column.upper()
        value = value.strip()
        if value.upper() == "DEFAULT":
            lines.append(f"CALL 'SQLPUT' USING '{TABLE_CODES[table]}' '{COLUMN_CODES[column]}' 'D' 'DEFAULT'")
        elif value.upper() == "CURRENT TIMESTAMP":
            lines.append(f"CALL 'SQLPUT' USING '{TABLE_CODES[table]}' '{COLUMN_CODES[column]}' 'T' 'CURRENT'")
        else:
            host = value.lstrip(":").upper()
            lines.append(f"CALL 'SQLPUT' USING '{TABLE_CODES[table]}' '{COLUMN_CODES[column]}' '{tag(host)}' {host}")
    lines.append(f"CALL 'SQLEXEC' USING '{TABLE_CODES[table]}' SQLCODE")
    return "\n".join("           " + line for line in lines)


def preprocess(text: str, source: Path, driver: bool = False) -> str:
    text = re.sub(r"(?im)^[ \t]*PROCESS SQL[ \t]*\.?[ \t]*$", "", text)
    text = copybooks(text, source)
    text = re.sub(
        r"(?ims)^[ \t]*EXEC\s+SQL\s+INSERT\s+INTO\s+([A-Z0-9_-]+)\s*"
        r"\(\s*(.*?)\s*\)\s*VALUES\s*\(\s*(.*?)\s*\)\s*END-EXEC",
        sql_insert,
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
        lambda m: f"CALL 'CICSABEND' USING '{m.group(1)}'",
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
        if "WS-REQUIRED-CA-LEN" in text:
            text = text.replace(
                "PROCEDURE DIVISION USING DFHCOMMAREA.",
                "PROCEDURE DIVISION USING DFHCOMMAREA.\n"
                "           MOVE ZERO TO WS-REQUIRED-CA-LEN.",
                1,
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
