package com.coggtm.airlift.web;

import com.coggtm.airlift.mirror.MirrorEngine;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@RestController
public class PolicyController {
    private final MirrorEngine engine = new MirrorEngine();

    @PostMapping(value = "/GENAPP/{program}", consumes = {
            MediaType.APPLICATION_JSON_VALUE, MediaType.APPLICATION_XML_VALUE
    })
    public ResponseEntity<byte[]> handle(@PathVariable String program,
                                         @RequestBody byte[] body,
                                         @RequestHeader(HttpHeaders.CONTENT_TYPE) String contentType) {
        var requestId = ServiceContract.requestId(program);
        var values = ServiceContract.parse(contentType, body);
        var image = ServiceContract.toImage(requestId, values);
        var result = engine.process(1, requiredLength(requestId), image);
        var response = ServiceContract.render(contentType, requestId, values,
                result.returnCode(), result.policyNumber(), result.lastChanged());
        var mediaType = contentType.toLowerCase(Locale.ROOT).contains("xml")
                ? MediaType.APPLICATION_XML : MediaType.APPLICATION_JSON;
        return ResponseEntity.ok().contentType(mediaType).body(response.getBytes(StandardCharsets.UTF_8));
    }

    private int requiredLength(String requestId) {
        return switch (requestId) {
            case "01AMOT" -> 28 + 137;
            case "01AEND" -> 28 + 124;
            case "01AHOU" -> 28 + 130;
            case "01ACOM" -> 28 + 1174;
            default -> 28;
        };
    }
}
