package com.coggtm.airlift.mirror;

import com.coggtm.airlift.commarea.CommareaCodec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Faithful customer-add control path; unlike the policy mirror, it has no traps. */
public final class ReferenceEngine {
    private static final int HEADER_LENGTH = 18;
    private static final int REQUIRED_LENGTH = HEADER_LENGTH + 72;
    private final List<String> output = new ArrayList<>();

    public void run(Path fixtureFile, Path outputFile) throws IOException {
        output.clear();
        try (var reader = Files.newBufferedReader(fixtureFile, StandardCharsets.US_ASCII)) {
            String line;
            int fixture = 0;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    continue;
                }
                fixture++;
                if (line.length() < 5 + CommareaCodec.IMAGE_LENGTH) {
                    throw new IllegalArgumentException("fixture " + fixture + " is short");
                }
                int length = Integer.parseInt(line.substring(0, 5));
                byte[] image = line.substring(5, 5 + CommareaCodec.IMAGE_LENGTH)
                        .getBytes(StandardCharsets.US_ASCII);
                process(fixture, length, image);
            }
        }
        Files.write(outputFile, output, StandardCharsets.UTF_8);
    }

    private void process(int fixture, int length, byte[] image) {
        if (length == 0) {
            output.add(result(fixture, "00", "0000000000", "LGCA"));
            return;
        }
        if (length < REQUIRED_LENGTH) {
            output.add(result(fixture, "98", "0000000000", ""));
            return;
        }

        int customer = 100_000_001 + fixture;
        output.add("SQL\t" + fixture + "\tCUSTOMER\t0");
        addBind(fixture, "CUSTOMER", "CUSTOMERNUMBER", Integer.toString(customer));
        addCharBind(fixture, image, "FIRSTNAME", "CA-FIRST-NAME");
        addCharBind(fixture, image, "LASTNAME", "CA-LAST-NAME");
        addCharBind(fixture, image, "DATEOFBIRTH", "CA-DOB");
        addCharBind(fixture, image, "HOUSENAME", "CA-HOUSE-NAME");
        addCharBind(fixture, image, "HOUSENUMBER", "CA-HOUSE-NUM");
        addCharBind(fixture, image, "POSTCODE", "CA-POSTCODE");
        addCharBind(fixture, image, "PHONEMOBILE", "CA-PHONE-MOBILE");
        addCharBind(fixture, image, "PHONEHOME", "CA-PHONE-HOME");
        addCharBind(fixture, image, "EMAILADDRESS", "CA-EMAIL-ADDRESS");
        output.add(result(fixture, "00", String.format("%010d", customer), ""));
    }

    private void addCharBind(int fixture, byte[] image, String column, String descriptorName) {
        var descriptor = CommareaCodec.descriptorMap("02ACUS").get(descriptorName);
        addBind(fixture, "CUSTOMER", column, CommareaCodec.hexField(image, descriptor));
    }

    private void addBind(int fixture, String table, String column, String value) {
        output.add("BIND\t" + fixture + "\t" + table + "." + column + "\t"
                + column + "=" + value);
    }

    private String result(int fixture, String code, String customer, String abend) {
        return "RESULT\t" + String.format("%04d", fixture) + "\t" + code + "\t"
                + customer + "\t" + abend;
    }
}
