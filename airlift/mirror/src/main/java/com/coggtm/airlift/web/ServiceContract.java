package com.coggtm.airlift.web;

import com.coggtm.airlift.commarea.CommareaCodec;
import com.coggtm.airlift.commarea.FieldDescriptor;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class ServiceContract {
    public static String requestId(String path) {
        return switch (path.substring(path.lastIndexOf('/') + 1).toUpperCase(Locale.ROOT)) {
            case "LGAPOLM1" -> "01AMOT";
            case "LGAPOLE1" -> "01AEND";
            case "LGAPOLH1" -> "01AHOU";
            case "LGAPOLB1" -> "01ACOM";
            default -> throw new IllegalArgumentException("unknown service URI " + path);
        };
    }

    public static Map<String, String> parse(String contentType, byte[] body) {
        if (contentType.toLowerCase(Locale.ROOT).contains("xml")) {
            return parseXml(body);
        }
        try {
            var tree = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(body);
            var result = new LinkedHashMap<String, String>();
            tree.fields().forEachRemaining(entry -> result.put(entry.getKey(), entry.getValue().asText()));
            return result;
        } catch (Exception exception) {
            throw new IllegalArgumentException("invalid JSON request", exception);
        }
    }

    private static Map<String, String> parseXml(byte[] body) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "");
            factory.setAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "");
            var document = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(body));
            var result = new LinkedHashMap<String, String>();
            var children = document.getDocumentElement().getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                var child = children.item(i);
                if (child.getNodeType() == org.w3c.dom.Node.ELEMENT_NODE) {
                    result.put(child.getNodeName(), child.getTextContent());
                }
            }
            return result;
        } catch (Exception exception) {
            throw new IllegalArgumentException("invalid XML request", exception);
        }
    }

    public static byte[] toImage(String requestId, Map<String, String> values) {
        var image = CommareaCodec.blankImage();
        for (var descriptor : CommareaCodec.descriptors(requestId)) {
            var key = serviceName(descriptor);
            var value = values.get(key);
            if (value == null) {
                continue;
            }
            if (descriptor.kind() == FieldDescriptor.Kind.ZONED
                    && !isCommercialTextField(requestId, descriptor)) {
                CommareaCodec.encodeZoned(image, descriptor, Long.parseLong(value.trim()));
            } else {
                CommareaCodec.encodeChar(image, descriptor, value);
            }
        }
        return image;
    }

    public static String serviceName(FieldDescriptor descriptor) {
        var name = descriptor.name().toLowerCase(Locale.ROOT);
        if (name.startsWith("ca-")) {
            name = name.substring(3);
        }
        var pieces = name.split("-");
        var result = new StringBuilder(pieces[0]);
        for (int i = 1; i < pieces.length; i++) {
            result.append(Character.toUpperCase(pieces[i].charAt(0))).append(pieces[i].substring(1));
        }
        return result.toString();
    }

    public static String render(String contentType, String requestId, Map<String, String> values,
                                String returnCode, String policyNumber, String lastChanged) {
        var response = new LinkedHashMap<>(values);
        response.put("returnCode", returnCode);
        response.put("policyNum", policyNumber);
        if (!lastChanged.isEmpty()) {
            response.put("lastchanged", lastChanged);
        }
        if (contentType.toLowerCase(Locale.ROOT).contains("xml")) {
            var body = new StringBuilder("<response>");
            response.forEach((key, value) -> body.append('<').append(key).append('>')
                    .append(escapeXml(value)).append("</").append(key).append('>'));
            return body.append("</response>").toString();
        }
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(response);
        } catch (Exception exception) {
            throw new IllegalStateException("cannot render JSON response", exception);
        }
    }

    private static String escapeXml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
    }

    private static boolean isCommercialTextField(String requestId, FieldDescriptor descriptor) {
        return "01ACOM".equals(requestId)
                && descriptor.name().matches("CA-B-(FirePeril|FirePremium|CrimePeril|CrimePremium|"
                + "FloodPeril|FloodPremium|WeatherPeril|WeatherPremium|Status)");
    }

    private ServiceContract() {
    }
}
