package com.coggtm.airlift.commarea;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CommareaCodec {
    public static final int IMAGE_LENGTH = 32_500;
    private static final byte SPACE = (byte) ' ';
    private static final List<FieldDescriptor> COMMON = List.of(
            field("CA-REQUEST-ID", "X(6)", 0, 6, FieldDescriptor.Kind.CHAR),
            field("CA-RETURN-CODE", "9(2)", 6, 2, FieldDescriptor.Kind.ZONED),
            field("CA-CUSTOMER-NUM", "9(10)", 8, 10, FieldDescriptor.Kind.ZONED),
            field("CA-POLICY-NUM", "9(10)", 18, 10, FieldDescriptor.Kind.ZONED),
            field("CA-ISSUE-DATE", "X(10)", 28, 10, FieldDescriptor.Kind.CHAR),
            field("CA-EXPIRY-DATE", "X(10)", 38, 10, FieldDescriptor.Kind.CHAR),
            field("CA-LASTCHANGED", "X(26)", 48, 26, FieldDescriptor.Kind.CHAR),
            field("CA-BROKERID", "9(10)", 74, 10, FieldDescriptor.Kind.ZONED),
            field("CA-BROKERSREF", "X(10)", 84, 10, FieldDescriptor.Kind.CHAR),
            field("CA-PAYMENT", "9(6)", 94, 6, FieldDescriptor.Kind.ZONED)
    );
    private static final Map<String, List<FieldDescriptor>> VIEWS = Map.of(
            "01AMOT", view(
                    field("CA-M-MAKE", "X(15)", 100, 15, FieldDescriptor.Kind.CHAR),
                    field("CA-M-MODEL", "X(15)", 115, 15, FieldDescriptor.Kind.CHAR),
                    field("CA-M-VALUE", "9(6)", 130, 6, FieldDescriptor.Kind.ZONED),
                    field("CA-M-REGNUMBER", "X(7)", 136, 7, FieldDescriptor.Kind.CHAR),
                    field("CA-M-COLOUR", "X(8)", 143, 8, FieldDescriptor.Kind.CHAR),
                    field("CA-M-CC", "9(4)", 151, 4, FieldDescriptor.Kind.ZONED),
                    field("CA-M-MANUFACTURED", "X(10)", 155, 10, FieldDescriptor.Kind.CHAR),
                    field("CA-M-PREMIUM", "9(6)", 165, 6, FieldDescriptor.Kind.ZONED),
                    field("CA-M-ACCIDENTS", "9(6)", 171, 6, FieldDescriptor.Kind.ZONED)
            ),
            "01AEND", view(
                    field("CA-E-WITH-PROFITS", "X", 100, 1, FieldDescriptor.Kind.CHAR),
                    field("CA-E-EQUITIES", "X", 101, 1, FieldDescriptor.Kind.CHAR),
                    field("CA-E-MANAGED-FUND", "X", 102, 1, FieldDescriptor.Kind.CHAR),
                    field("CA-E-FUND-NAME", "X(10)", 103, 10, FieldDescriptor.Kind.CHAR),
                    field("CA-E-TERM", "99", 113, 2, FieldDescriptor.Kind.ZONED),
                    field("CA-E-SUM-ASSURED", "9(6)", 115, 6, FieldDescriptor.Kind.ZONED),
                    field("CA-E-LIFE-ASSURED", "X(31)", 121, 31, FieldDescriptor.Kind.CHAR),
                    field("CA-E-PADDING-DATA", "X(32348)", 152, 32_348, FieldDescriptor.Kind.CHAR)
            ),
            "01AHOU", view(
                    field("CA-H-PROPERTY-TYPE", "X(15)", 100, 15, FieldDescriptor.Kind.CHAR),
                    field("CA-H-BEDROOMS", "9(3)", 115, 3, FieldDescriptor.Kind.ZONED),
                    field("CA-H-VALUE", "9(8)", 118, 8, FieldDescriptor.Kind.ZONED),
                    field("CA-H-HOUSE-NAME", "X(20)", 126, 20, FieldDescriptor.Kind.CHAR),
                    field("CA-H-HOUSE-NUMBER", "X(4)", 146, 4, FieldDescriptor.Kind.CHAR),
                    field("CA-H-POSTCODE", "X(8)", 150, 8, FieldDescriptor.Kind.CHAR)
            ),
            "01ACOM", view(
                    field("CA-B-Address", "X(255)", 100, 255, FieldDescriptor.Kind.CHAR),
                    field("CA-B-Postcode", "X(8)", 355, 8, FieldDescriptor.Kind.CHAR),
                    field("CA-B-Latitude", "X(11)", 363, 11, FieldDescriptor.Kind.CHAR),
                    field("CA-B-Longitude", "X(11)", 374, 11, FieldDescriptor.Kind.CHAR),
                    field("CA-B-Customer", "X(255)", 385, 255, FieldDescriptor.Kind.CHAR),
                    field("CA-B-PropType", "X(255)", 640, 255, FieldDescriptor.Kind.CHAR),
                    field("CA-B-FirePeril", "9(4)", 895, 4, FieldDescriptor.Kind.ZONED),
                    field("CA-B-FirePremium", "9(8)", 899, 8, FieldDescriptor.Kind.ZONED),
                    field("CA-B-CrimePeril", "9(4)", 907, 4, FieldDescriptor.Kind.ZONED),
                    field("CA-B-CrimePremium", "9(8)", 911, 8, FieldDescriptor.Kind.ZONED),
                    field("CA-B-FloodPeril", "9(4)", 919, 4, FieldDescriptor.Kind.ZONED),
                    field("CA-B-FloodPremium", "9(8)", 923, 8, FieldDescriptor.Kind.ZONED),
                    field("CA-B-WeatherPeril", "9(4)", 931, 4, FieldDescriptor.Kind.ZONED),
                    field("CA-B-WeatherPremium", "9(8)", 935, 8, FieldDescriptor.Kind.ZONED),
                    field("CA-B-Status", "9(4)", 943, 4, FieldDescriptor.Kind.ZONED),
                    field("CA-B-RejectReason", "X(255)", 947, 255, FieldDescriptor.Kind.CHAR)
            )
    );
    private static final List<FieldDescriptor> CUSTOMER = view(
            field("CA-FIRST-NAME", "X(10)", 18, 10, FieldDescriptor.Kind.CHAR),
            field("CA-LAST-NAME", "X(20)", 28, 20, FieldDescriptor.Kind.CHAR),
            field("CA-DOB", "X(10)", 48, 10, FieldDescriptor.Kind.CHAR),
            field("CA-HOUSE-NAME", "X(20)", 58, 20, FieldDescriptor.Kind.CHAR),
            field("CA-HOUSE-NUM", "X(4)", 78, 4, FieldDescriptor.Kind.CHAR),
            field("CA-POSTCODE", "X(8)", 82, 8, FieldDescriptor.Kind.CHAR),
            field("CA-NUM-POLICIES", "9(3)", 90, 3, FieldDescriptor.Kind.ZONED),
            field("CA-PHONE-MOBILE", "X(20)", 93, 20, FieldDescriptor.Kind.CHAR),
            field("CA-PHONE-HOME", "X(20)", 113, 20, FieldDescriptor.Kind.CHAR),
            field("CA-EMAIL-ADDRESS", "X(100)", 133, 100, FieldDescriptor.Kind.CHAR)
    );

    private static FieldDescriptor field(String name, String pic, int offset, int length,
                                         FieldDescriptor.Kind kind) {
        return new FieldDescriptor(name, pic, offset, length, kind);
    }

    private static List<FieldDescriptor> view(FieldDescriptor... fields) {
        var all = new ArrayList<>(COMMON);
        all.addAll(List.of(fields));
        return List.copyOf(all);
    }

    public static List<FieldDescriptor> descriptors(String requestId) {
        if ("02ACUS".equals(requestId)) {
            return CUSTOMER;
        }
        return VIEWS.getOrDefault(requestId, COMMON);
    }

    public static Map<String, FieldDescriptor> descriptorMap(String requestId) {
        var result = new LinkedHashMap<String, FieldDescriptor>();
        for (var descriptor : descriptors(requestId)) {
            result.put(descriptor.name(), descriptor);
        }
        return result;
    }

    public static byte[] blankImage() {
        var image = new byte[IMAGE_LENGTH];
        Arrays.fill(image, SPACE);
        return image;
    }

    public static String decodeChar(byte[] image, FieldDescriptor descriptor) {
        return new String(image, descriptor.offset(), descriptor.length(), StandardCharsets.US_ASCII);
    }

    public static long decodeZoned(byte[] image, FieldDescriptor descriptor) {
        var text = decodeChar(image, descriptor).trim();
        return text.isEmpty() ? 0 : Long.parseLong(text);
    }

    public static void encodeChar(byte[] image, FieldDescriptor descriptor, String value) {
        var bytes = value.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length > descriptor.length()) {
            throw new IllegalArgumentException(descriptor.name() + " exceeds " + descriptor.length() + " bytes");
        }
        Arrays.fill(image, descriptor.offset(), descriptor.offset() + descriptor.length(), SPACE);
        System.arraycopy(bytes, 0, image, descriptor.offset(), bytes.length);
    }

    public static void encodeZoned(byte[] image, FieldDescriptor descriptor, long value) {
        var text = Long.toString(value);
        if (text.length() > descriptor.length() || value < 0) {
            throw new IllegalArgumentException(descriptor.name() + " does not fit " + descriptor.pic());
        }
        encodeChar(image, descriptor, "0".repeat(descriptor.length() - text.length()) + text);
    }

    public static int decodeComp(byte[] image, FieldDescriptor descriptor) {
        int value = 0;
        for (int i = 0; i < descriptor.length(); i++) {
            value = (value << 8) | (image[descriptor.offset() + i] & 0xff);
        }
        if (descriptor.length() < 4 && (image[descriptor.offset()] & 0x80) != 0) {
            value |= -1 << (descriptor.length() * 8);
        }
        return value;
    }

    public static void encodeComp(byte[] image, FieldDescriptor descriptor, int value) {
        for (int i = descriptor.length() - 1; i >= 0; i--) {
            image[descriptor.offset() + i] = (byte) value;
            value >>= 8;
        }
    }

    /** COBOL MOVE from a zoned decimal to a binary host keeps low-order digits. */
    public static long moveZonedToComp(String zoned, int digits) {
        var number = new BigInteger(zoned.trim().isEmpty() ? "0" : zoned.trim());
        var modulus = BigInteger.TEN.pow(digits);
        return number.mod(modulus).longValue();
    }

    /** Codec capability for packed decimal; no field in this estate uses COMP-3. */
    public static byte[] encodeComp3(BigDecimal value, int totalDigits, int scale) {
        var scaled = value.movePointRight(scale).abs().toBigIntegerExact();
        var digits = String.format("%0" + totalDigits + "d", scaled);
        if (digits.length() > totalDigits) {
            throw new IllegalArgumentException("COMP-3 value exceeds declared digits");
        }
        if (totalDigits % 2 == 0) {
            digits = "0" + digits;
        }
        var nibbles = new ArrayList<Integer>();
        for (char digit : digits.toCharArray()) {
            nibbles.add(digit - '0');
        }
        nibbles.add(value.signum() < 0 ? 0x0d : 0x0c);
        byte[] result = new byte[(nibbles.size() + 1) / 2];
        int nibble = 0;
        for (int i = 0; i < result.length; i++) {
            int high = nibbles.get(nibble++);
            int low = nibble < nibbles.size() ? nibbles.get(nibble++) : 0;
            result[i] = (byte) ((high << 4) | low);
        }
        return result;
    }

    public static BigDecimal decodeComp3(byte[] packed, int totalDigits, int scale) {
        var digits = new StringBuilder();
        for (int i = 0; i < packed.length; i++) {
            int value = packed[i] & 0xff;
            if (i == packed.length - 1) {
                digits.append(value >>> 4);
                int sign = value & 0x0f;
                if (totalDigits % 2 == 0) {
                    digits.deleteCharAt(0);
                }
                return new BigDecimal(new BigInteger(digits.toString()), scale)
                        .multiply(sign == 0x0d ? BigDecimal.valueOf(-1) : BigDecimal.ONE);
            }
            digits.append(value >>> 4).append(value & 0x0f);
        }
        throw new IllegalArgumentException("empty COMP-3 value");
    }

    public static String hex(byte[] bytes) {
        var result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(String.format("%02x", value & 0xff));
        }
        return result.toString();
    }

    public static String hexField(byte[] image, FieldDescriptor descriptor) {
        return hex(Arrays.copyOfRange(image, descriptor.offset(), descriptor.offset() + descriptor.length()));
    }

    private CommareaCodec() {
    }
}
