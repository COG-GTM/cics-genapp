package com.coggtm.airlift.commarea;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class CommareaCodecTest {
    @Test
    void imageAndViewsUseTheFullCommarea() {
        assertEquals(32_500, CommareaCodec.IMAGE_LENGTH);
        assertEquals(32_500, CommareaCodec.blankImage().length);
        assertEquals(177, CommareaCodec.descriptors("01AMOT").stream()
                .mapToInt(FieldDescriptor::length).sum());
    }

    @Test
    void fixedAndZonedValuesRoundTrip() {
        var image = CommareaCodec.blankImage();
        var fields = CommareaCodec.descriptorMap("01AMOT");
        CommareaCodec.encodeChar(image, fields.get("CA-M-MAKE"), "Legacy");
        CommareaCodec.encodeZoned(image, fields.get("CA-CUSTOMER-NUM"), 1234);
        assertEquals("Legacy         ", CommareaCodec.decodeChar(image, fields.get("CA-M-MAKE")));
        assertEquals(1234, CommareaCodec.decodeZoned(image, fields.get("CA-CUSTOMER-NUM")));
    }

    @Test
    void compUsesBigEndianTwosComplement() {
        var image = CommareaCodec.blankImage();
        var descriptor = new FieldDescriptor("N", "S9(4) COMP", 0, 2, FieldDescriptor.Kind.COMP);
        CommareaCodec.encodeComp(image, descriptor, -2);
        assertArrayEquals(new byte[]{(byte) 0xff, (byte) 0xfe}, new byte[]{image[0], image[1]});
        assertEquals(-2, CommareaCodec.decodeComp(image, descriptor));
    }

    @Test
    void comp3SupportsScaleAndSign() {
        var positive = CommareaCodec.encodeComp3(new BigDecimal("123.45"), 5, 2);
        var negative = CommareaCodec.encodeComp3(new BigDecimal("-123.45"), 5, 2);
        assertEquals(new BigDecimal("123.45"), CommareaCodec.decodeComp3(positive, 5, 2));
        assertEquals(new BigDecimal("-123.45"), CommareaCodec.decodeComp3(negative, 5, 2));
    }

    @Test
    void lowOrderMoveIsExplicit() {
        assertEquals(234_567_890L, CommareaCodec.moveZonedToComp("1234567890", 9));
    }
}
