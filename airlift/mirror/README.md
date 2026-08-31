# Airlift Java mirror

The mirror has two deliberately visible layers:

1. The Spring Boot service layer accepts JSON or XML at the four `DFHLS2WS`
   shaped URIs.
2. The COMMAREA layer encodes and decodes the 32,500-byte image from
   `base/src/lgcmarea.cpy`, then applies the `LGAPOL01`/`LGAPDB01` behavior.

The codec implements `PIC X`, zoned display numerics, big-endian `COMP`, and
scaled `COMP-3`. `COMP-3` is a tested codec capability only: `base/` contains
no `COMP-3` or packed-decimal field, so this estate does not exercise it.

The four `AIRLIFT-TRAP` comments intentionally preserve naive mirror behavior.
The mirror tests assert that behavior so `mvn -q verify` remains green; the
COBOL-to-mirror parity run is the control that exposes the differences.
