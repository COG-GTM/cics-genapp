#!/usr/bin/env python3
"""Generate the checked-in Airlift inventory from the untouched base tree."""

from __future__ import annotations

import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
BASE = ROOT / "base"
SRC = BASE / "src"
CNTL = BASE / "cntl"
OUT = ROOT / "airlift" / "INVENTORY.md"


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8", errors="replace")


def program_rows() -> list[dict[str, object]]:
    rows = []
    for path in sorted(SRC.glob("*.cbl")):
        text = read(path)
        cics = re.findall(r"\bEXEC\s+CICS\s+([A-Z]+)", text, re.I)
        sql = len(re.findall(r"\bEXEC\s+SQL\b", text, re.I))
        has_vsam = bool(re.search(r"\b(VSAM|READ|WRITE|REWRITE|DELETE)\b", text, re.I)
                        and "vs" in path.stem.lower())
        has_db2 = sql > 0
        store = "both" if has_db2 and has_vsam else "DB2" if has_db2 else "VSAM" if has_vsam else "none"
        rows.append({
            "name": path.stem.upper(),
            "loc": len(text.splitlines()),
            "cics": len(cics),
            "sql": sql,
            "store": store,
        })
    return rows


def transactions() -> list[tuple[str, str]]:
    result = []
    for path in sorted(CNTL.glob("cdef12*.jcl")):
        text = read(path)
        for match in re.finditer(
            r"DEFINE\s+TRANSACTION\(\s*([^)]+)\s*\)(.*?)(?=\n\s*DEFINE\s+|\Z)",
            text,
            re.I | re.S,
        ):
            tx = match.group(1).strip()
            program = re.search(r"PROGRAM\(\s*([^)]+)\s*\)", match.group(2), re.I)
            if tx and program:
                pair = (tx, program.group(1).strip())
                if pair not in result:
                    result.append(pair)
    return result


def copybook_users() -> dict[str, list[str]]:
    users: dict[str, list[str]] = {path.stem.upper(): [] for path in SRC.glob("*.cpy")}
    for path in sorted(SRC.glob("*.cbl")):
        text = read(path)
        for copy in re.findall(r"\b(?:COPY|INCLUDE)\s+([A-Z0-9-]+)", text, re.I):
            name = copy.upper()
            if name in users:
                users[name].append(path.stem.upper())
    return {key: sorted(set(value)) for key, value in sorted(users.items())}


def calls() -> list[tuple[str, str, str]]:
    result = []
    for path in sorted(SRC.glob("*.cbl")):
        text = read(path)
        for verb, quoted, bare in re.findall(
            r"EXEC\s+CICS\s+(LINK|XCTL).*?PROGRAM\((?:'([^']+)'|([A-Z0-9-]+))\)",
            text, re.I | re.S,
        ):
            result.append((path.stem.upper(), verb.upper(), (quoted or bare).upper()))
        for target in re.findall(r"\bCALL\s+['\"]([^'\"]+)['\"]", text, re.I):
            result.append((path.stem.upper(), "CALL", target.upper()))
    return sorted(set(result))


def service_facts() -> list[str]:
    facts = []
    policy = read(CNTL / "wsaap01.jcl")
    customer = read(CNTL / "wsaac01.jcl")
    policy_pgm = re.search(r"PGMNAME\s*=\s*([A-Z0-9]+)", policy, re.I)
    customer_pgm = re.search(r"PGMNAME\s*=\s*([A-Z0-9]+)", customer, re.I)
    policy_uris = re.findall(r"URI\s*=\s*([A-Z0-9/]+)", policy, re.I)
    policy_members = re.findall(r"(?:REQMEM|RESPMEM)\s*=\s*([A-Z0-9]+)", policy, re.I)
    customer_uri = re.search(r"URI\s*=\s*([A-Z0-9/]+)", customer, re.I)
    customer_member = re.search(r"REQMEM\s*=\s*([A-Z0-9]+)", customer, re.I)
    if policy_pgm and policy_uris and policy_members:
        facts.append(
            f"`wsaap01.jcl` invokes `DFHLS2WS` four times for `{policy_pgm.group(1).upper()}` "
            f"with `PGMINT=COMMAREA`, publishing `{', '.join(policy_uris)}`; "
            f"the request/response members are `{', '.join(sorted(set(policy_members)))}`."
        )
    if customer_pgm and customer_uri and customer_member:
        facts.append(
            f"`wsaac01.jcl` invokes `DFHLS2WS` for `{customer_pgm.group(1).upper()}` "
            f"with `PGMINT=COMMAREA`, publishing `{customer_uri.group(1).upper()}` "
            f"with request/response member `{customer_member.group(1).upper()}`."
        )
    return facts


def render() -> str:
    rows = program_rows()
    tx = transactions()
    copies = copybook_users()
    graph = calls()
    cbl_count = len(rows)
    total_loc = sum(int(row["loc"]) for row in rows)
    total_cics = sum(int(row["cics"]) for row in rows)
    total_sql = sum(int(row["sql"]) for row in rows)
    links = [row for row in graph if row[1] in {"LINK", "XCTL"}]
    fanout: dict[str, int] = {}
    fanin: dict[str, int] = {}
    for source, _, target in graph:
        fanout[source] = fanout.get(source, 0) + 1
        fanin[target] = fanin.get(target, 0) + 1
    row_by_name = {str(row["name"]): row for row in rows}
    store_weight = {"none": 0, "DB2": 2, "VSAM": 2, "both": 4}
    ranked = []
    for name, row in row_by_name.items():
        fo, fi = fanout.get(name, 0), fanin.get(name, 0)
        score = 2 * fo + 3 * fi + float(row["loc"]) / 100 + store_weight[str(row["store"])]
        if name.startswith("LGTEST") or name in {"LGSETUP", "LGASTAT1"}:
            score += 10
        ranked.append((name, score, fo, fi))
    ranked.sort(key=lambda item: (item[1], item[0]))
    add_policy = row_by_name.get("LGAPOL01", {})
    add_policy_db = row_by_name.get("LGAPDB01", {})
    out = [
        "# Airlift inventory",
        "",
        "Generated by `tools/inventory.py`; rerun `make -C airlift inventory` after changing the read-only source tree.",
        "",
        "## Scope totals",
        "",
        f"- COBOL programs: **{cbl_count}**",
        f"- Physical source lines: **{total_loc}**",
        f"- `EXEC CICS` statements: **{total_cics}**",
        f"- `EXEC SQL` statements: **{total_sql}**",
        "",
        "## Programs",
        "",
        "| Program | LOC | EXEC CICS | EXEC SQL | Data store |",
        "|---|---:|---:|---:|---|",
    ]
    out.extend(
        f"| `{r['name']}` | {r['loc']} | {r['cics']} | {r['sql']} | {r['store']} |" for r in rows
    )
    out += ["", "## Transactions and driver programs", "", "| Transaction | Program |", "|---|---|"]
    out.extend(f"| `{a}` | `{b}` |" for a, b in tx)
    out += ["", "## Copybooks and users", "", "| Copybook | Users |", "|---|---|"]
    out.extend(f"| `{name}` | {', '.join(f'`{u}`' for u in users)} |" for name, users in copies.items())
    out += ["", "## Call graph", "", "| Caller | Verb | Target |", "|---|---|---|"]
    out.extend(f"| `{a}` | `{b}` | `{c}` |" for a, b, c in graph)
    out += [
        "",
        "## What is safe to lift first",
        "",
        "Ranking uses a lift-difficulty score: `2 × fan-out + 3 × fan-in + LOC/100 + "
        "data-store weight`, counting `LINK`, `XCTL`, and static `CALL` edges. DB2/VSAM/both "
        "add 2/2/4 points; test drivers and setup/statistics utilities add 10 points. "
        "Lower scores are safer to lift first.",
        "",
        "| Rank | Program | Score | Fan-out | Fan-in |",
        "|---:|---|---:|---:|---:|",
    ]
    out.extend(
        f"| {i} | `{name}` | {score:.2f} | {fo} | {fi} |"
        for i, (name, score, fo, fi) in enumerate(ranked, 1)
    )
    out += [
        "",
        f"The add-policy slice is the first lift because `LGAPOL01` is {add_policy.get('loc', 0)} "
        f"LOC with fan-out {fanout.get('LGAPOL01', 0)} and fan-in {fanin.get('LGAPOL01', 0)}, "
        f"while `LGAPDB01` is {add_policy_db.get('loc', 0)} LOC with fan-out "
        f"{fanout.get('LGAPDB01', 0)} and fan-in {fanin.get('LGAPDB01', 0)}. Both are "
        "DB2-only service-boundary programs with no VSAM state; `LGAPOL01` is the narrow "
        "entrypoint and `LGAPDB01` contains the isolated write path. Test drivers and "
        "setup/statistics utilities are explicitly penalized rather than presented as lift candidates.",
    ]
    out += [
        "",
        "## Service-boundary findings",
        "",
        *service_facts(),
        "",
        "`lgwebst5.cbl` is **not** a web-service front end. It is the Business Monitor statistics "
        "collector: a repeating transaction using GENA named counters and a TSQ, the "
        "`GENAST3TEMP` document template, four `EXEC CICS` verbs, and no `EXEC SQL` or LINK "
        "to policy/customer programs.",
        "",
        "## Not verified",
        "",
        "- Generated WSDL element naming was not verified: DFHLS2WS produces it at install time "
        "under `<ZFSHOME>/genapp/wsdir/`, and those generated artifacts are not checked in.",
        "- Runtime CICS/Db2 execution behavior was not verified on this workstation; this inventory "
        "is derived from source and JCL text only.",
        "",
    ]
    return "\n".join(out)


def main() -> None:
    OUT.write_text(render(), encoding="utf-8")
    print(f"wrote {OUT}")


if __name__ == "__main__":
    main()
