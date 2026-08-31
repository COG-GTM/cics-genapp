package com.coggtm.airlift.mirror;

import com.coggtm.airlift.commarea.CommareaCodec;
import com.coggtm.airlift.web.ServiceContract;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static java.util.Map.entry;

class MirrorEngineTest {
    @Test
    void serviceNamesFollowTheDocumentedDeterministicRule() {
        var fields = CommareaCodec.descriptorMap("01AMOT");
        assertEquals("mRegnumber", ServiceContract.serviceName(fields.get("CA-M-REGNUMBER")));
        assertEquals("customerNum", ServiceContract.serviceName(fields.get("CA-CUSTOMER-NUM")));
    }

    @Test
    void trapBehaviorIsTheExpectedNaiveMirrorBehavior() {
        var image = ServiceContract.toImage("01AMOT", Map.ofEntries(
                entry("requestId", "01AMOT"),
                entry("customerNum", "1234567890"),
                entry("brokerid", "1987654321"),
                entry("issueDate", "2024-01-01"),
                entry("expiryDate", "2025-01-01"),
                entry("brokersref", "R 12345678"),
                entry("payment", "123456"),
                entry("mMake", "Legacy Sedan"),
                entry("mModel", "Legacy Model"),
                entry("mValue", "45000"),
                entry("mRegnumber", "A 12  B"),
                entry("mColour", "Blue"),
                entry("mCc", "1998"),
                entry("mManufactured", "2018-01-01"),
                entry("mPremium", "500"),
                entry("mAccidents", "0")));
        var result = new MirrorEngine().process(1, 165, image);
        assertEquals("70", result.returnCode());
    }
}
