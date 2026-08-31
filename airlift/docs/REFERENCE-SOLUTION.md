# Airlift reference solution

The reference branch is a presenter control, not a replacement for the
trapped policy mirror on the PR branch. It is branched from
`devin/1787949562-airlift-mirror` and is intentionally not merged back.

Reference branch:

```text
devin/1787949562-airlift-reference
```

## Measured parity

The PR branch, after correcting unrelated error-path behavior but before
removing the four declared traps, measured:

```text
6683/7258 fields at parity
total mismatches=575
T1=13
T2=35
T3=525
T4=2
unclassified=0
```

The reference branch measured:

```text
7258/7258 fields at parity
```

The policy identity sequence is compared by value because both sides start at
1000001 and consume one identity only after each successful policy insert.
`LASTCHANGED` is compared for its fixed 26-character format rather than
runtime value.

## One-line semantic fixes

- **T1:** apply `moveZonedToComp(customerOrBroker, 9)` before binding the
  ten-digit COMMAREA value, matching `base/src/lgapdb01.cbl:176` and `:264`.
- **T2:** COBOL copies exactly `EIBCALEN - WS-REQUIRED-CA-LEN` bytes; the
  naive rewrite treats that length as exclusive and copies one byte fewer,
  matching `base/src/lgapdb01.cbl:339-345`.
- **T3:** preserve the complete fixed-width CHAR value, including trailing
  blanks, matching `base/src/lgapdb01.cbl:269-287`.
- **T4:** evaluate unknown request IDs before the length check and retain the
  two-character zoned return code, matching
  `base/src/lgapdb01.cbl:184-213`.

T1 is this estate's real instance of the customer's named decimal
truncation-risk class; it is not COMP-3. T2 is this estate's
inclusive-versus-exclusive byte-count risk; it is not date arithmetic.
