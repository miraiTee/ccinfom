package reports;

import java.io.PrintWriter;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class ReportPrinter {
    private ReportPrinter() {}

    // For reports that run their own query and print their own layout:
    // call this at the end to offer the CSV export.
    public static void offerExport(Scanner s, String title, List<String> preamble,
                                   String[] headers, List<String[]> rows) {
        System.out.print("Export to CSV? (y/n): ");
        if (s.nextLine().trim().equalsIgnoreCase("y")) export(title, preamble, headers, rows);
    }

    // For simple reports (draft worklist, peak interval): runs the query, prints, offers export.
    public static void run(Connection conn, Scanner s, String title, String sql, Object... params) {
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) stmt.setObject(i + 1, params[i]);
            try (ResultSet rs = stmt.executeQuery()) {
                ResultSetMetaData md = rs.getMetaData();
                int n = md.getColumnCount();
                String[] headers = new String[n];
                for (int i = 0; i < n; i++) headers[i] = md.getColumnLabel(i + 1);

                List<String[]> rows = new ArrayList<>();
                while (rs.next()) {
                    String[] row = new String[n];
                    for (int i = 0; i < n; i++) {
                        String v = rs.getString(i + 1);
                        row[i] = v == null ? "-" : v;
                    }
                    rows.add(row);
                }

                System.out.println("\n" + title);
                if (rows.isEmpty()) {
                    System.out.println("No matching rows. This does not mean zero traffic was recorded.");
                    return;
                }
                System.out.println(String.join(" | ", headers));
                for (String[] row : rows) System.out.println(String.join(" | ", row));
                System.out.println("Rows: " + rows.size());

                offerExport(s, title, List.of(title), headers, rows);
            }
        } catch (SQLException e) {
            System.out.println("Could not run report: " + e.getMessage());
        }
    }

    private static void export(String title, List<String> preamble,
                               String[] headers, List<String[]> rows) {
        String name = title.replaceAll("[^A-Za-z0-9]+", "_") + "_"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".csv";
        try (PrintWriter out = new PrintWriter(name, "UTF-8")) {
            for (String line : preamble) out.println(csvLine(new String[] { line }));
            out.println();
            out.println(csvLine(headers));
            for (String[] row : rows) out.println(csvLine(row));
            System.out.println("Saved to " + name);
        } catch (Exception e) {
            System.out.println("Could not write file: " + e.getMessage());
        }
    }

    private static String csvLine(String[] cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(cells[i].replace("\"", "\"\"")).append('"');
        }
        return sb.toString();
    }
}