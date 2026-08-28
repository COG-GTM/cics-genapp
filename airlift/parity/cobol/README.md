# COBOL parity harness

This harness compiles copies of the real `base/src/lgapol01.cbl`,
`lgapdb01.cbl`, `lgacus01.cbl`, and `lgacdb01.cbl`; `base/` is never edited.
`precics.py` only removes the CICS/Db2 envelope and replaces it with calls to
the small C shim. The policy and customer business arithmetic remains the real
COBOL source.

The shim records SQL bind calls, monotonic identity values, a fixed
`LASTCHANGED`, and the returned code. VSAM (`LGAPVS01`, `LGACVS01`), customer
security (`LGACDB02`), and transient-data-queue (`LGSTSQ`) side effects are
outside this lifted slice and are no-op stub calls.

The identity sequence is deliberately order-dependent, just like the DB2
identity column. The fixture-order regression excludes the identity-derived
policy-number fields while comparing all other observable fields.

## GnuCOBOL truncation result

Verified with GnuCOBOL 3.1.2 using:

```text
cobc -x -std=ibm -fbinary-truncate
```

Moving `PIC 9(10)` value `1234567890` to `PIC S9(9) COMP` displayed
`+0234567890`: the low-order nine digits were retained, matching the IBM
Enterprise COBOL behavior required by this slice. `-fbinary-size=32` was not
usable (3.1.2 accepts only the documented ranges `2-4-8`, `1-2-4-8`, or
`1--8`), and was not needed.

No construct in the lifted policy/customer slice required a golden-fixture
fallback. The two explicitly absent classes are integer division in premium
calculation and inclusive/exclusive date arithmetic: this estate contains no
`COMPUTE`, `DIVIDE`, or `MULTIPLY` in `base/src/*.cbl`, and dates/premiums arrive
as COMMAREA inputs.
