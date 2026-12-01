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
import java.util.List;

/***
 * This class acts as the database URL to be passed through the
 * DB Connection. Nothing else except a container for the URL
 */

public class Database {
    private static final String SERVER_URL = "jdbc:mysql://localhost:3306/";
    private static final String DB_NAME = "G10_edsatraffic";
    private static final String SCRIPT_DIR = "db_files/update";

    private String url;

    public Database() {
        this.url = SERVER_URL + DB_NAME;
    }

    public String getURL() { return url; }

    /** Creates the database from the update script if it doesn't exist yet. */
    public void ensureExists(String username, String password) throws SQLException, IOException {
        // Check if db exists in information schema
        try (Connection server = DriverManager.getConnection(SERVER_URL, username, password)) {
            if (exists(server)) {
                return;
            }
        System.out.println("Database '" + DB_NAME + "' not found. Creating it...");
        System.out.println("Please wait, this may take a few seconds...");

        try {
            runScript(server, findCreationScript());
        } catch (SQLException | IOException e) {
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

    private File findCreationScript() throws IOException {
        File dir = new File(SCRIPT_DIR);
        File[] matches = dir.listFiles((d, name) ->
                name.contains("Creation_Script") && name.endsWith(".sql"));
        if (matches == null || matches.length == 0) {
            throw new IOException("Creation script not found in " + dir.getAbsolutePath());
        }
        return matches[0];
    }

    /** Run sql script for db */
    private void runScript(Connection conn, File script) throws IOException, SQLException {
        List<String> lines = Files.readAllLines(script.toPath());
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