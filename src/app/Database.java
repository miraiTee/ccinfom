// mago
package app;
 
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;
 
/***
 * This class acts as the database URL to be passed through the
 * DB Connection. Initializes the db if not yet exist in machine
 * (tables and data first, then roles and staff accounts).
 *
 * The roles script holds placeholders such as __ADMIN_PW__ instead of real
 * passwords. They are filled in at setup time with passwords typed by the
 * person running setup, so no real password lives in the repo.
 */
 
public class Database {
    private static final String SERVER_URL = "jdbc:mysql://localhost:3306/";
    private static final String DB_NAME = "G10_edsatraffic";
    private static final String SCRIPT_DIR = "db_files/update";

    /** Matches placeholders like __ADMIN_PW__ that were never filled in. */
    private static final Pattern PLACEHOLDER = Pattern.compile("__[A-Z]+_PW__");
 
    private String url;
 
    public Database() {
        this.url = SERVER_URL + DB_NAME;
    }
 
    public String getURL() { return url; }
 
    /**
     * Creates the database from the update scripts if it doesn't exist yet.
     * The first run must use an account that can CREATE databases and
     * CREATE USER (such as root), since the roles script creates staff accounts.
     *
     * @param staffPasswords asked only when the database actually has to be built;
     *                       maps each placeholder (e.g. "__ADMIN_PW__") to its password.
     */
    public void ensureExists(String username, String password,
                             Supplier<Map<String, String>> staffPasswords) throws SQLException, IOException {
        // Check if db exists in information schema
        try (Connection server = DriverManager.getConnection(SERVER_URL, username, password)) {
            if (exists(server)) {
                return;
            }

            // Only now do we know the staff passwords are needed
            Map<String, String> secrets = staffPasswords.get();

            System.out.println("Database '" + DB_NAME + "' not found. Creating it...");
            System.out.println("Please wait, this may take a few seconds...");
 
            try {
                runScript(server, findScript("Creation_Script"), Collections.emptyMap());
                runScript(server, findScript("Roles_Script"), secrets);
            } catch (SQLException | IOException e) {
                // Roll back the partial build so the next login retries from scratch
                try (Statement st = server.createStatement()) {
                    st.execute("DROP DATABASE IF EXISTS " + DB_NAME);
                } catch (SQLException dropError) {
                    e.addSuppressed(dropError);
                }
                throw e;
            }
 
            System.out.println("Database created.");
        }
    }
 
    private boolean exists(Connection server) throws SQLException {
        String sql = "SELECT 1 FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = ?";
        try (PreparedStatement ps = server.prepareStatement(sql)) {
            ps.setString(1, DB_NAME);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }
 
    /** Finds the .sql file in db_files/update whose name contains the keyword. */
    private File findScript(String keyword) throws IOException {
        File dir = new File(SCRIPT_DIR);
        File[] matches = dir.listFiles((d, name) ->
                name.contains(keyword) && name.endsWith(".sql"));
        if (matches == null || matches.length == 0) {
            throw new IOException(keyword + " script not found in " + dir.getAbsolutePath());
        }
        return matches[0];
    }

    /**
     * Fills placeholders in one script line. Passwords are escaped so a quote or
     * backslash in them can't break out of the SQL string.
     */
    private String fill(String line, Map<String, String> secrets) {
        String result = line;
        for (Map.Entry<String, String> e : secrets.entrySet()) {
            String safe = e.getValue().replace("\\", "\\\\").replace("'", "''");
            result = result.replace(e.getKey(), safe);
        }
        return result;
    }
 
    /** Run sql script for db */
    private void runScript(Connection conn, File script, Map<String, String> secrets)
            throws IOException, SQLException {
        // Fill placeholders first, and refuse to run if any are left over
        List<String> lines = new ArrayList<>();
        for (String raw : Files.readAllLines(script.toPath())) {
            String line = fill(raw, secrets);
            String t = line.trim();
            boolean comment = t.startsWith("--") || t.startsWith("#");
            if (!comment && PLACEHOLDER.matcher(line).find()) {
                throw new IOException("Script " + script.getName()
                        + " has a placeholder with no password: " + t);
            }
            lines.add(line);
        }

        String fullText = String.join("\n", lines).toUpperCase();
 
        try (Statement st = conn.createStatement()) {
            // If the script doesn't create the schema itself, do it here
            if (!fullText.contains("CREATE DATABASE") && !fullText.contains("CREATE SCHEMA")) {
                st.execute("CREATE DATABASE IF NOT EXISTS " + DB_NAME);
                st.execute("USE " + DB_NAME);
            }
 
            String delimiter = ";";
            StringBuilder buffer = new StringBuilder();
 
            for (String line : lines) {
                String trimmed = line.trim();
 
                if (trimmed.isEmpty() || trimmed.startsWith("--") || trimmed.startsWith("#")) continue;
                if (trimmed.startsWith("/*") && !trimmed.startsWith("/*!") && trimmed.endsWith("*/")) continue;
 
                if (trimmed.toUpperCase().startsWith("DELIMITER ")) {
                    delimiter = trimmed.substring(10).trim();
                    continue;
                }
 
                buffer.append(line).append("\n");
 
                if (trimmed.endsWith(delimiter)) {
                    String sql = buffer.toString().trim();
                    sql = sql.substring(0, sql.length() - delimiter.length()).trim();
                    buffer.setLength(0);
                    if (!sql.isEmpty()) st.execute(sql);
                }
            }
        }
    }
}