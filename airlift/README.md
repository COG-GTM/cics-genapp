# Airlift online transaction demo

This is a credential-free modernization demonstration for the online
transactional half of GenApp. It runs the real COBOL add-policy path on the
left and a Java 21/Spring Boot mirror on the right, then compares their
SQL, bind, and result streams field by field.

## The two-layer story

The outer layer is a service contract: JSON/XML requests are mapped to the
same policy operations and mapped back to JSON/XML responses. This shape is a
**customer-stated requirement**, because the customer said the estate is
fronted by CICS Web Services exchanging XML/JSON; it is not inferred from the
COBOL source alone.

The repo-derived boundary is documented by `base/cntl/wsaap01.jcl`: four
`DFHLS2WS` definitions publish the policy URIs, use `PGMNAME=LGAPOL01`, and
specify `PGMINT=COMMAREA`. `base/cntl/wsaac01.jcl` does the same for
`LGACUS01` and `GENAPP/LGACUS01`. Under that service layer, the mirror uses
the exact 32,500-byte `lgcmarea.cpy` image and mirrors the business behavior
of `LGAPOL01`/`LGAPDB01`.

`base/src/lgwebst5.cbl` is **not** the service front end. The inventory check
found it is the Business Monitor statistics collector: it records GENA
counters in a TSQ and does not dispatch policy or customer services.

For the customer control slice, the harness deliberately exercises the
DB2-identity path in `LGACDB01` rather than the optional CICS named-counter
path. H2 assigns each generated customer number from its identity sequence;
this is an explicit harness choice, not a fixture-derived shortcut.

## Quick start

The complete run is credential-free and normally takes less than five
minutes. Maven may download build dependencies; runtime execution uses no
network, credentials, mainframe, DB2, or paid service.

```text
make -C airlift setup
make -C airlift test
make -C airlift verify-reference
make -C airlift verify
```

`verify-reference` runs the already-correct customer-add control slice
(`LGACUS01` → `LGACDB01`) and must pass. `verify` runs the policy mirror with
four deliberately planted naive-rewrite traps and therefore exits nonzero.

Success looks like:

```text
make verify-reference  ->  286/286 fields at parity      (exit 0)
make verify            ->  6683/7258 fields at parity     (exit 1)
```

Both lines together are the point. The control slice proves the harness
detects nothing when the two sides agree; the policy slice then reports 575
mismatches, all attributable to the four planted traps, on a mirror whose own
build and unit tests are green. A green build with 575 wrong answers is the
failure mode a naive rewrite actually ships.

## The four visible traps

The mirror intentionally differs from COBOL in four auditable places:

1. T1 keeps all ten customer/broker digits instead of the low-order nine
   retained by the COBOL `PIC 9(10)` to `PIC S9(9) COMP` move.
2. T2's naive rewrite treats the endowment length as exclusive and copies one
   byte fewer; COBOL copies exactly `EIBCALEN - WS-REQUIRED-CA-LEN` bytes.
3. T3 trims trailing blanks from fixed-width character values.
4. T4 checks length before request-id and emits a non-zoned zero in one path.

`parity/traps.json` records the expected fields and the contradicting source
line. `parity/present_traps.py` attributes failures only after the neutral
comparator has found them; any mismatch outside the manifest is unclassified
and fails the presentation check.

## Not verified / not present

The codec supports `COMP-3` with scale and has unit tests for it, but no field
in this estate is packed decimal: the COMMAREA fields are character data,
with zoned display numerics and binary host variables used around DB2.

This demo does not emulate a live CICS region, DFHLS2WS-generated WSDL
artifacts, DB2 execution, VSAM/TSQ side effects, or date/premium arithmetic.
There is no `COMPUTE`, `DIVIDE`, or `MULTIPLY` and no date arithmetic in this
slice; premiums and policy dates arrive as inputs. The customer named
division and inclusive/exclusive date arithmetic are therefore not claims
made by this online demo. Those classes belong in the separate batch/data-side
modernization demonstration, not invented here.
