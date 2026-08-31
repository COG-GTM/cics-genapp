package com.coggtm.airlift.web;

import com.coggtm.airlift.commarea.CommareaCodec;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceContractTest {
    @Test
    void rejectsXmlDtdsInsteadOfResolvingEntities() {
        var xml = """
                <!DOCTYPE request [
                  <!ENTITY secret SYSTEM "file:///etc/passwd">
                ]>
                <request><mMake>&secret;</mMake></request>
                """.getBytes(StandardCharsets.UTF_8);

        var exception = assertThrows(IllegalArgumentException.class,
                () -> ServiceContract.parse("application/xml", xml));
        assertTrue(exception.getMessage().contains("invalid XML request"));
    }

    @Test
    void commercialTextPreservesTheServiceBytesInNumericCommareaSlots() {
        var image = ServiceContract.toImage("01ACOM", Map.of(
                "bFireperil", "12  ",
                "bFirepremium", " 123   ",
                "bCrimeperil", "    "));
        var fields = CommareaCodec.descriptorMap("01ACOM");

        assertEquals("12  ", CommareaCodec.decodeChar(image, fields.get("CA-B-FirePeril")));
        assertEquals(" 123    ", CommareaCodec.decodeChar(image, fields.get("CA-B-FirePremium")));
        assertEquals("    ", CommareaCodec.decodeChar(image, fields.get("CA-B-CrimePeril")));
    }

    @Test
    void responseUsesDatabaseTimestampForJsonAndXml() {
        var values = Map.of("lastchanged", "request-value");
        var json = ServiceContract.render("application/json", "01AMOT", values,
                "00", "1000001", "2024-01-01-00.00.00.000000");
        var xml = ServiceContract.render("application/xml", "01AMOT", values,
                "00", "1000001", "2024-01-01-00.00.00.000000");

        assertTrue(json.contains("\"lastchanged\":\"2024-01-01-00.00.00.000000\""));
        assertTrue(!json.contains("request-value"));
        assertTrue(xml.contains("<lastchanged>2024-01-01-00.00.00.000000</lastchanged>"));
        assertTrue(!xml.contains("request-value"));
    }
}
