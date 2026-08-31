package com.coggtm.airlift.mirror;

import com.coggtm.airlift.commarea.CommareaCodec;
import com.coggtm.airlift.commarea.FieldDescriptor;
import org.h2.jdbcx.JdbcDataSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Faithful customer-add control path; unlike the policy mirror, it has no traps.
 *
 * The harness deliberately selects LGACDB01's DB2 identity path rather than
 * the optional CICS named-counter path.
 */
public final class ReferenceEngine {
    private static final int REQUIRED_LENGTH = 18 + 72;
    private static final AtomicInteger DATABASES = new AtomicInteger();
    private final Connection connection;

    public ReferenceEngine() {
        try {
            var dataSource = new JdbcDataSource();
            dataSource.setURL("jdbc:h2:mem:airlift-reference" + DATABASES.incrementAndGet()
                    + ";MODE=DB2;DB_CLOSE_DELAY=-1");
            connection = dataSource.getConnection();
            try (var schema = getClass().getResourceAsStream("/schema.sql");
                 var statement = connection.createStatement()) {
                if (schema == null) {
                    throw new IllegalStateException("schema.sql is missing");
                }
                statement.execute(new String(schema.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (Exception exception) {
            throw new IllegalStateException("cannot initialize H2 customer reference", exception);
        }
    }

    public void run(Path fixtureFile, Path outputFile) throws IOException {
        var output = new ArrayList<String>();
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
                process(fixture, length, image, output);
            }
        }
        Files.write(outputFile, output, StandardCharsets.UTF_8);
    }

    private void process(int fixture, int length, byte[] image, List<String> output) {
        var initialCustomer = CommareaCodec.decodeChar(image, descriptor("CA-CUSTOMER-NUM"));
        if (length == 0) {
            result(output, fixture, "00", initialCustomer, "LGCA");
            return;
        }
        if (length < REQUIRED_LENGTH) {
            result(output, fixture, "98", initialCustomer, "");
            return;
        }

        var binds = new ArrayList<Bind>();
        binds.add(new Bind("CUSTOMER", "CUSTOMERNUMBER", "DEFAULT"));
        addCharBind(binds, image, "FIRSTNAME", "CA-FIRST-NAME");
        addCharBind(binds, image, "LASTNAME", "CA-LAST-NAME");
        addCharBind(binds, image, "DATEOFBIRTH", "CA-DOB");
        addCharBind(binds, image, "HOUSENAME", "CA-HOUSE-NAME");
        addCharBind(binds, image, "HOUSENUMBER", "CA-HOUSE-NUM");
        addCharBind(binds, image, "POSTCODE", "CA-POSTCODE");
        addCharBind(binds, image, "PHONEMOBILE", "CA-PHONE-MOBILE");
        addCharBind(binds, image, "PHONEHOME", "CA-PHONE-HOME");
        addCharBind(binds, image, "EMAILADDRESS", "CA-EMAIL-ADDRESS");

        long customer;
        int sqlCode = 0;
        try {
            customer = insertCustomer(image);
        } catch (SQLException exception) {
            customer = 0;
            sqlCode = exception.getErrorCode() == 0 ? -1 : exception.getErrorCode();
        }
        emitSql(output, fixture, "CUSTOMER", sqlCode);
        emitBinds(output, fixture, binds);
        result(output, fixture, sqlCode == 0 ? "00" : "90",
                sqlCode == 0 ? String.format("%010d", customer) : initialCustomer, "");
    }

    private long insertCustomer(byte[] image) throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO customer(customerNumber, firstName, lastName, dateOfBirth, houseName, " +
                        "houseNumber, postcode, phonemobile, phonehome, emailaddress) " +
                        "VALUES (DEFAULT, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, charValue(image, "CA-FIRST-NAME"));
            statement.setString(2, charValue(image, "CA-LAST-NAME"));
            statement.setString(3, charValue(image, "CA-DOB"));
            statement.setString(4, charValue(image, "CA-HOUSE-NAME"));
            statement.setString(5, charValue(image, "CA-HOUSE-NUM"));
            statement.setString(6, charValue(image, "CA-POSTCODE"));
            statement.setString(7, charValue(image, "CA-PHONE-MOBILE"));
            statement.setString(8, charValue(image, "CA-PHONE-HOME"));
            statement.setString(9, charValue(image, "CA-EMAIL-ADDRESS"));
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("H2 did not return customer identity");
                }
                return keys.getLong(1);
            }
        }
    }

    private void addCharBind(List<Bind> binds, byte[] image, String column, String descriptorName) {
        binds.add(new Bind("CUSTOMER", column, CommareaCodec.hexField(image, descriptor(descriptorName))));
    }

    private String charValue(byte[] image, String name) {
        return CommareaCodec.decodeChar(image, descriptor(name));
    }

    private FieldDescriptor descriptor(String name) {
        var descriptor = CommareaCodec.descriptorMap("02ACUS").get(name);
        if (descriptor == null) {
            throw new IllegalArgumentException("unknown customer COMMAREA field " + name);
        }
        return descriptor;
    }

    private void emitSql(List<String> output, int fixture, String table, int code) {
        output.add("SQL\t" + fixture + "\t" + table + "\t" + code);
    }

    private void emitBinds(List<String> output, int fixture, List<Bind> binds) {
        for (var bind : binds) {
            output.add("BIND\t" + fixture + "\t" + bind.table() + "." + bind.column()
                    + "\t" + bind.column() + "=" + bind.value());
        }
    }

    private void result(List<String> output, int fixture, String code, String customer, String abend) {
        output.add("RESULT\t" + String.format("%04d", fixture) + "\t" + code
                + "\t" + customer + "\t" + abend);
    }

    private record Bind(String table, String column, String value) {
    }
}
