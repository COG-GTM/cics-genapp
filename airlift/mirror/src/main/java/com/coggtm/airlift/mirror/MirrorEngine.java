package com.coggtm.airlift.mirror;

import com.coggtm.airlift.commarea.CommareaCodec;
import com.coggtm.airlift.commarea.FieldDescriptor;
import org.h2.jdbcx.JdbcDataSource;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class MirrorEngine {
    private static final int HEADER_LENGTH = 28;
    private static final int[] CUSTOMER_SET = {100_000_001, 100_000_100};
    private static final AtomicInteger DATABASES = new AtomicInteger();
    private static final String DATABASE_TIMESTAMP = "2024-01-01-00.00.00.000000";
    private final Connection connection;

    public MirrorEngine() {
        try {
            var dataSource = new JdbcDataSource();
            dataSource.setURL("jdbc:h2:mem:airlift" + DATABASES.incrementAndGet()
                    + ";MODE=DB2;DB_CLOSE_DELAY=-1");
            connection = dataSource.getConnection();
            try (var schema = getClass().getResourceAsStream("/schema.sql");
                 var statement = connection.createStatement()) {
                if (schema == null) {
                    throw new IllegalStateException("schema.sql is missing");
                }
                statement.execute(new String(schema.readAllBytes(), StandardCharsets.UTF_8));
            }
            seedCustomers();
        } catch (Exception exception) {
            throw new IllegalStateException("cannot initialize H2 mirror", exception);
        }
    }

    private void seedCustomers() throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO customer(customerNumber) VALUES (?)")) {
            for (int customer = CUSTOMER_SET[0]; customer <= CUSTOMER_SET[1]; customer++) {
                statement.setInt(1, customer);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    public void run(Path fixtureFile, Path outputFile) throws IOException {
        var transcript = new ArrayList<String>();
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
                process(fixture, length, image, transcript);
            }
        }
        Files.write(outputFile, transcript, StandardCharsets.UTF_8);
    }

    public MirrorResult process(int fixture, int length, byte[] image) {
        return process(fixture, length, image, new ArrayList<>());
    }

    private MirrorResult process(int fixture, int length, byte[] image, List<String> output) {
        var requestId = charValue(image, "CA-REQUEST-ID", null);
        if (length == 0) {
            return result(fixture, "00", "0000000000", "LGCA", "", output);
        }
        if (length < HEADER_LENGTH) {
            return result(fixture, "98", "0000000000", "", "", output);
        }
        int required = requiredLength(requestId);
        // AIRLIFT-TRAP-4: base/src/lgapdb01.cbl:184-213 checks request-id before length.
        if (required == 0 || length < required) {
            // The naive rewrite collapses an unknown request id into "commarea too short".
            return result(fixture, "98", "0000000000", "", "", output);
        }

        var binds = new ArrayList<Bind>();
        long customer = CommareaCodec.decodeZoned(image, descriptor("CA-CUSTOMER-NUM"));
        int sqlCode;
        long policyNumber;
        String lastChanged = "";
        boolean transactionOpen = false;
        try {
            connection.setAutoCommit(false);
            transactionOpen = true;
            policyNumber = insertPolicy(image, binds, customer);
            lastChanged = readLastChanged(policyNumber);
            sqlCode = 0;
        } catch (SQLException exception) {
            rollback(transactionOpen);
            if (isForeignKey(exception)) {
                sqlCode = -530;
                policyNumber = 0;
            } else {
                sqlCode = -1;
                policyNumber = 0;
            }
        }
        emitSql(output, fixture, "POLICY", sqlCode);
        emitBinds(output, fixture, binds);
        if (sqlCode == -530) {
            return result(fixture, "70", "0000000000", "", "", output);
        }
        if (sqlCode != 0) {
            return result(fixture, "90", "0000000000", "", "", output);
        }

        var specific = new ArrayList<Bind>();
        appendSpecificBinds(image, requestId, length, policyNumber, specific);
        try {
            insertSpecific(requestId, image, length, policyNumber);
            connection.commit();
            connection.setAutoCommit(true);
            emitSql(output, fixture, table(requestId), 0);
        } catch (SQLException exception) {
            rollback(transactionOpen);
            emitSql(output, fixture, table(requestId), -1);
            emitBinds(output, fixture, specific);
            // AIRLIFT-ABEND: base/src/lgapdb01.cbl:389-395 abends LGSQ after
            // a subtype failure so CICS backs out the POLICY insert.
            return result(fixture, "90", Long.toString(policyNumber), "LGSQ", lastChanged, output);
        }
        emitBinds(output, fixture, specific);
        return result(fixture, "00", Long.toString(policyNumber), "", lastChanged, output);
    }

    private int requiredLength(String requestId) {
        return switch (requestId) {
            case "01AMOT" -> 28 + 137;
            case "01AEND" -> 28 + 124;
            case "01AHOU" -> 28 + 130;
            case "01ACOM" -> 28 + 1174;
            default -> 0;
        };
    }

    private long insertPolicy(byte[] image, List<Bind> binds, long customer) throws SQLException {
        var issueDate = charValue(image, "CA-ISSUE-DATE", null);
        var expiryDate = charValue(image, "CA-EXPIRY-DATE", null);
        // AIRLIFT-TRAP-1: base/src/lgapdb01.cbl:176 and :264 move PIC 9(10) to PIC S9(9) COMP.
        var broker = rawNumber(image, "CA-BROKERID");
        var reference = charValue(image, "CA-BROKERSREF", "BROKERSREFERENCE");
        var payment = numberValue(image, "CA-PAYMENT");
        binds.add(new Bind("POLICY", "POLICYNUMBER", "DEFAULT"));
        binds.add(new Bind("POLICY", "CUSTOMERNUMBER", Long.toString(customer)));
        binds.add(new Bind("POLICY", "ISSUEDATE", hex(image, "CA-ISSUE-DATE")));
        binds.add(new Bind("POLICY", "EXPIRYDATE", hex(image, "CA-EXPIRY-DATE")));
        binds.add(new Bind("POLICY", "POLICYTYPE", hexAscii(policyType(charValue(image, "CA-REQUEST-ID", null)))));
        binds.add(new Bind("POLICY", "LASTCHANGED", "CURRENT"));
        binds.add(new Bind("POLICY", "BROKERID", Long.toString(broker)));
        binds.add(new Bind("POLICY", "BROKERSREFERENCE", hexAscii(reference)));
        binds.add(new Bind("POLICY", "PAYMENT", Integer.toString(payment)));
        if (!customerExists(customer)) {
            throw new SQLException("customer is not present", "23506", 23506);
        }
        try (var statement = connection.prepareStatement(
                "INSERT INTO policy(customerNumber, issueDate, expiryDate, policyType, lastChanged, " +
                        "brokerId, brokersReference, payment) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, customer);
            statement.setString(2, issueDate);
            statement.setString(3, expiryDate);
            statement.setString(4, policyType(charValue(image, "CA-REQUEST-ID", null)));
            statement.setString(5, DATABASE_TIMESTAMP);
            statement.setLong(6, broker);
            statement.setString(7, reference);
            statement.setInt(8, payment);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("H2 did not return policy identity");
                }
                long policy = keys.getLong(1);
                return policy;
            }
        }
    }

    private boolean customerExists(long customer) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT 1 FROM customer WHERE customerNumber = ?")) {
            statement.setLong(1, customer);
            try (var result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private void appendSpecificBinds(byte[] image, String requestId, int length, long policyNumber,
                                     List<Bind> binds) {
        binds.add(new Bind(table(requestId), "POLICYNUMBER", Long.toString(policyNumber)));
        switch (requestId) {
            case "01AMOT" -> {
                binds.add(charBind(image, "MAKE", "CA-M-MAKE"));
                binds.add(charBind(image, "MODEL", "CA-M-MODEL"));
                binds.add(new Bind("MOTOR", "VALUE", Integer.toString(numberValue(image, "CA-M-VALUE"))));
                binds.add(charBind(image, "REGNUMBER", "CA-M-REGNUMBER"));
                binds.add(charBind(image, "COLOUR", "CA-M-COLOUR"));
                binds.add(new Bind("MOTOR", "CC", Integer.toString(numberValue(image, "CA-M-CC"))));
                binds.add(charBind(image, "YEAROFMANUFACTURE", "CA-M-MANUFACTURED"));
                binds.add(new Bind("MOTOR", "PREMIUM", Integer.toString(numberValue(image, "CA-M-PREMIUM"))));
                binds.add(new Bind("MOTOR", "ACCIDENTS", Integer.toString(numberValue(image, "CA-M-ACCIDENTS"))));
            }
            case "01AEND" -> {
                binds.add(charBind(image, "WITHPROFITS", "CA-E-WITH-PROFITS"));
                binds.add(charBind(image, "EQUITIES", "CA-E-EQUITIES"));
                binds.add(charBind(image, "MANAGEDFUND", "CA-E-MANAGED-FUND"));
                binds.add(charBind(image, "FUNDNAME", "CA-E-FUND-NAME"));
                binds.add(new Bind("ENDOWMENT", "TERM", Integer.toString(numberValue(image, "CA-E-TERM"))));
                binds.add(new Bind("ENDOWMENT", "SUMASSURED", Integer.toString(numberValue(image, "CA-E-SUM-ASSURED"))));
                binds.add(charBind(image, "LIFEASSURED", "CA-E-LIFE-ASSURED"));
                int padding = Math.max(0, length - (28 + 124));
                // AIRLIFT-TRAP-2: base/src/lgapdb01.cbl:339-345 copies exactly
                // EIBCALEN - WS-REQUIRED-CA-LEN bytes; this rewrite treats that
                // length as exclusive and copies one byte fewer.
                int mirrorPadding = Math.max(0, padding - 1);
                if (padding > 0) {
                    binds.add(new Bind("ENDOWMENT", "PADDINGDATA",
                            mirrorPadding + ":" + hexRange(image, 152, mirrorPadding)));
                }
            }
            case "01AHOU" -> {
                binds.add(charBind(image, "PROPERTYTYPE", "CA-H-PROPERTY-TYPE"));
                binds.add(new Bind("HOUSE", "BEDROOMS", Integer.toString(numberValue(image, "CA-H-BEDROOMS"))));
                binds.add(new Bind("HOUSE", "VALUE", Integer.toString(numberValue(image, "CA-H-VALUE"))));
                binds.add(charBind(image, "HOUSENAME", "CA-H-HOUSE-NAME"));
                binds.add(charBind(image, "HOUSENUMBER", "CA-H-HOUSE-NUMBER"));
                binds.add(charBind(image, "POSTCODE", "CA-H-POSTCODE"));
            }
            case "01ACOM" -> {
                binds.add(new Bind("COMMERCIAL", "REQUESTDATE", hex(image, "CA-LASTCHANGED")));
                binds.add(new Bind("COMMERCIAL", "STARTDATE", hex(image, "CA-ISSUE-DATE")));
                binds.add(new Bind("COMMERCIAL", "RENEWALDATE", hex(image, "CA-EXPIRY-DATE")));
                binds.add(charBind(image, "COMMERCIAL", "ADDRESS", "CA-B-Address"));
                binds.add(charBind(image, "COMMERCIAL", "ZIPCODE", "CA-B-Postcode"));
                binds.add(charBind(image, "COMMERCIAL", "LATITUDEN", "CA-B-Latitude"));
                binds.add(charBind(image, "COMMERCIAL", "LONGITUDEW", "CA-B-Longitude"));
                binds.add(charBind(image, "COMMERCIAL", "CUSTOMER", "CA-B-Customer"));
                binds.add(charBind(image, "COMMERCIAL", "PROPERTYTYPE", "CA-B-PropType"));
                binds.add(new Bind("COMMERCIAL", "FIREPERIL", Integer.toString(numberValue(image, "CA-B-FirePeril"))));
                binds.add(new Bind("COMMERCIAL", "FIREPREMIUM", Integer.toString(numberValue(image, "CA-B-FirePremium"))));
                binds.add(new Bind("COMMERCIAL", "CRIMEPERIL", Integer.toString(numberValue(image, "CA-B-CrimePeril"))));
                binds.add(new Bind("COMMERCIAL", "CRIMEPREMIUM", Integer.toString(numberValue(image, "CA-B-CrimePremium"))));
                binds.add(new Bind("COMMERCIAL", "FLOODPERIL", Integer.toString(numberValue(image, "CA-B-FloodPeril"))));
                binds.add(new Bind("COMMERCIAL", "FLOODPREMIUM", Integer.toString(numberValue(image, "CA-B-FloodPremium"))));
                binds.add(new Bind("COMMERCIAL", "WEATHERPERIL", Integer.toString(numberValue(image, "CA-B-WeatherPeril"))));
                binds.add(new Bind("COMMERCIAL", "WEATHERPREMIUM", Integer.toString(numberValue(image, "CA-B-WeatherPremium"))));
                binds.add(new Bind("COMMERCIAL", "STATUS", Integer.toString(numberValue(image, "CA-B-Status"))));
                binds.add(charBind(image, "COMMERCIAL", "REJECTIONREASON", "CA-B-RejectReason"));
            }
            default -> throw new IllegalArgumentException("unsupported request " + requestId);
        }
    }

    private void insertSpecific(String requestId, byte[] image, int length, long policyNumber) throws SQLException {
        switch (requestId) {
            case "01AMOT" -> {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO motor(policyNumber, make, model, \"value\", regNumber, colour, cc, " +
                                "yearOfManufacture, premium, accidents) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    statement.setLong(1, policyNumber);
                    statement.setString(2, charValue(image, "CA-M-MAKE", "MAKE"));
                    statement.setString(3, charValue(image, "CA-M-MODEL", "MODEL"));
                    statement.setInt(4, numberValue(image, "CA-M-VALUE"));
                    statement.setString(5, charValue(image, "CA-M-REGNUMBER", "REGNUMBER"));
                    statement.setString(6, charValue(image, "CA-M-COLOUR", "COLOUR"));
                    statement.setInt(7, numberValue(image, "CA-M-CC"));
                    statement.setString(8, charValue(image, "CA-M-MANUFACTURED", null));
                    statement.setInt(9, numberValue(image, "CA-M-PREMIUM"));
                    statement.setInt(10, numberValue(image, "CA-M-ACCIDENTS"));
                    statement.executeUpdate();
                }
            }
            case "01AEND" -> {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO endowment(policyNumber, equities, withProfits, managedFund, fundName, " +
                                "term, sumAssured, lifeAssured, paddingData) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    statement.setLong(1, policyNumber);
                    statement.setString(2, charValue(image, "CA-E-EQUITIES", null));
                    statement.setString(3, charValue(image, "CA-E-WITH-PROFITS", null));
                    statement.setString(4, charValue(image, "CA-E-MANAGED-FUND", null));
                    statement.setString(5, charValue(image, "CA-E-FUND-NAME", null));
                    statement.setInt(6, numberValue(image, "CA-E-TERM"));
                    statement.setInt(7, numberValue(image, "CA-E-SUM-ASSURED"));
                    statement.setString(8, charValue(image, "CA-E-LIFE-ASSURED", null));
                    int padding = Math.max(0, length - (28 + 124));
                    statement.setString(9, new String(image, 152, padding, StandardCharsets.US_ASCII));
                    statement.executeUpdate();
                }
            }
            case "01AHOU" -> {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO house(policyNumber, propertyType, bedrooms, \"value\", houseName, " +
                                "houseNumber, postcode) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                    statement.setLong(1, policyNumber);
                    statement.setString(2, charValue(image, "CA-H-PROPERTY-TYPE", null));
                    statement.setInt(3, numberValue(image, "CA-H-BEDROOMS"));
                    statement.setInt(4, numberValue(image, "CA-H-VALUE"));
                    statement.setString(5, charValue(image, "CA-H-HOUSE-NAME", null));
                    statement.setString(6, charValue(image, "CA-H-HOUSE-NUMBER", null));
                    statement.setString(7, charValue(image, "CA-H-POSTCODE", null));
                    statement.executeUpdate();
                }
            }
            case "01ACOM" -> {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO commercial(policyNumber, requestDate, startDate, renewalDate, address, " +
                                "zipcode, latitudeN, longitudeW, customer, propertyType, firePeril, firePremium, " +
                                "crimePeril, crimePremium, floodPeril, floodPremium, weatherPeril, weatherPremium, " +
                                "status, rejectionReason) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    statement.setLong(1, policyNumber);
                    statement.setString(2, charValue(image, "CA-LASTCHANGED", null));
                    statement.setString(3, charValue(image, "CA-ISSUE-DATE", null));
                    statement.setString(4, charValue(image, "CA-EXPIRY-DATE", null));
                    statement.setString(5, charValue(image, "CA-B-Address", "ADDRESS"));
                    statement.setString(6, charValue(image, "CA-B-Postcode", "ZIPCODE"));
                    statement.setString(7, charValue(image, "CA-B-Latitude", null));
                    statement.setString(8, charValue(image, "CA-B-Longitude", null));
                    statement.setString(9, charValue(image, "CA-B-Customer", null));
                    statement.setString(10, charValue(image, "CA-B-PropType", null));
                    statement.setString(11, Long.toString(numberValue(image, "CA-B-FirePeril")));
                    statement.setString(12, Long.toString(numberValue(image, "CA-B-FirePremium")));
                    statement.setString(13, Long.toString(numberValue(image, "CA-B-CrimePeril")));
                    statement.setString(14, Long.toString(numberValue(image, "CA-B-CrimePremium")));
                    statement.setString(15, Long.toString(numberValue(image, "CA-B-FloodPeril")));
                    statement.setString(16, Long.toString(numberValue(image, "CA-B-FloodPremium")));
                    statement.setString(17, Long.toString(numberValue(image, "CA-B-WeatherPeril")));
                    statement.setString(18, Long.toString(numberValue(image, "CA-B-WeatherPremium")));
                    statement.setString(19, Long.toString(numberValue(image, "CA-B-Status")));
                    statement.setString(20, charValue(image, "CA-B-RejectReason", null));
                    statement.executeUpdate();
                }
            }
            default -> throw new IllegalArgumentException("unsupported request " + requestId);
        }
    }

    private Bind charBind(byte[] image, String column, String name) {
        var value = charValue(image, name, column);
        return new Bind(tableForColumn(column), column, hexAscii(value));
    }

    private Bind charBind(byte[] image, String table, String column, String name) {
        var value = charValue(image, name, column);
        return new Bind(table, column, hexAscii(value));
    }

    private String tableForColumn(String column) {
        return switch (column) {
            case "MAKE", "MODEL", "REGNUMBER", "COLOUR", "YEAROFMANUFACTURE", "VALUE", "CC", "PREMIUM",
                    "ACCIDENTS" -> "MOTOR";
            case "PROPERTYTYPE", "HOUSENAME", "HOUSENUMBER", "POSTCODE", "BEDROOMS" -> "HOUSE";
            default -> "ENDOWMENT";
        };
    }

    private String charValue(byte[] image, String name, String trapColumn) {
        var descriptor = descriptor(name);
        var value = CommareaCodec.decodeChar(image, descriptor);
        if (trapColumn != null && List.of("BROKERSREFERENCE", "MAKE", "MODEL", "REGNUMBER", "COLOUR")
                .contains(trapColumn)) {
            // AIRLIFT-TRAP-3: base/src/lgapdb01.cbl:269-287 binds fixed CHAR widths including blanks.
            return value.stripTrailing();
        }
        return value;
    }

    private long rawNumber(byte[] image, String name) {
        return CommareaCodec.decodeZoned(image, descriptor(name));
    }

    private int numberValue(byte[] image, String name) {
        return Math.toIntExact(CommareaCodec.decodeZoned(image, descriptor(name)));
    }

    private FieldDescriptor descriptor(String name) {
        for (var descriptor : CommareaCodec.descriptors("01AMOT")) {
            if (descriptor.name().equals(name)) {
                return descriptor;
            }
        }
        for (var request : List.of("01AEND", "01AHOU", "01ACOM")) {
            for (var descriptor : CommareaCodec.descriptors(request)) {
                if (descriptor.name().equals(name)) {
                    return descriptor;
                }
            }
        }
        throw new IllegalArgumentException("unknown COMMAREA field " + name);
    }

    private String hex(byte[] image, String name) {
        return CommareaCodec.hexField(image, descriptor(name));
    }

    private String hexRange(byte[] image, int offset, int length) {
        return CommareaCodec.hex(Arrays.copyOfRange(image, offset, offset + length));
    }

    private String hexAscii(String value) {
        return CommareaCodec.hex(value.getBytes(StandardCharsets.US_ASCII));
    }

    private String policyType(String requestId) {
        return switch (requestId) {
            case "01AMOT" -> "M";
            case "01AEND" -> "E";
            case "01AHOU" -> "H";
            case "01ACOM" -> "C";
            default -> "?";
        };
    }

    private String table(String requestId) {
        return switch (requestId) {
            case "01AMOT" -> "MOTOR";
            case "01AEND" -> "ENDOWMENT";
            case "01AHOU" -> "HOUSE";
            case "01ACOM" -> "COMMERCIAL";
            default -> "POLICY";
        };
    }

    private boolean isForeignKey(SQLException exception) {
        return exception.getErrorCode() == 23506 || exception.getMessage().contains("REFERENTIAL");
    }

    private void rollback(boolean transactionOpen) {
        if (!transactionOpen) {
            return;
        }
        try {
            connection.rollback();
        } catch (SQLException exception) {
            throw new IllegalStateException("cannot roll back failed subtype transaction", exception);
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException exception) {
                throw new IllegalStateException("cannot restore H2 autocommit", exception);
            }
        }
    }

    private String readLastChanged(long policyNumber) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT lastChanged FROM policy WHERE policyNumber = ?")) {
            statement.setLong(1, policyNumber);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("H2 did not return policy timestamp");
                }
                return rows.getString(1);
            }
        }
    }

    private void emitSql(List<String> output, int fixture, String table, int code) {
        output.add("SQL\t" + fixture + "\t" + table + "\t" + code);
    }

    private void emitBinds(List<String> output, int fixture, List<Bind> binds) {
        for (var bind : binds) {
            output.add("BIND\t" + fixture + "\t" + bind.table() + "." + bind.column() + "\t"
                    + bind.column() + "=" + bind.value());
        }
    }

    private MirrorResult result(int fixture, String code, String policyNumber, String abend,
                                String lastChanged, List<String> output) {
        output.add("RESULT\t" + String.format("%04d", fixture) + "\t" + code + "\t"
                + policyNumber + "\t" + abend);
        return new MirrorResult(code, policyNumber, abend, lastChanged);
    }

    private record Bind(String table, String column, String value) {
    }
}
