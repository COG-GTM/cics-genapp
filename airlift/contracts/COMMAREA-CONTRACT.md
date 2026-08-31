# COMMAREA contract

The codec is derived from `base/src/lgcmarea.cpy`. It encodes a 32,500-byte
ASCII image with the common fields at offsets 1, 7, 9, 19, 29, 39, 49, 75,
85, and 95, followed by the policy-specific views at offset 101.

- `PIC X(n)` is right-blank-padded and never trimmed during encoding.
- `PIC 9(n)` display values are left-zero-filled and right-justified. Blank
  numeric input decodes as zero.
- `PIC S9(4)/S9(9) COMP` is big-endian two's complement in 2/4 bytes.
- `COMP-3` supports scale and sign nibbles in the codec, with unit tests.

No field in this estate uses `COMP-3` or packed decimal; all COMMAREA numeric
fields are character data. The mirror models the COBOL low-order-digit
behavior when a ten-digit zoned field moves to a nine-digit binary host field.
