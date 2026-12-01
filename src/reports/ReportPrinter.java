package reports;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class ReportPrinter {

    private ReportPrinter() {}

    /*
     * Prints a report using a consistent format.
     *
     * Includes:
     * - Report title
     * - Report information and filters
     * - Automatically aligned columns
     * - Total rows
     * - Empty result handling
     */
    public static void printReport(
            String title,
            List<String> header,
            String[] headers,
            List<String[]> rows) {

        System.out.println("\n============================================================");
        System.out.println("  " + title);
        System.out.println("============================================================");

        for (String line : header) {
            System.out.println(line);
        }

        System.out.println();

        if (rows.isEmpty()) {
            System.out.println("No records match the selected dates and filters.");
            System.out.println();
            return;
        }

        int[] widths = new int[headers.length];

        for (int i = 0; i < headers.length; i++) {
            widths[i] = headers[i].length();

            for (String[] row : rows) {
                String value = row[i] == null ? "-" : row[i];
                widths[i] = Math.max(widths[i], value.length());
            }
        }

        printRow(headers, widths);

        for (int width : widths) {
            System.out.print("-".repeat(width + 2) + "+");
        }

        System.out.println();

        for (String[] row : rows) {
            String[] safeRow = new String[row.length];

            for (int i = 0; i < row.length; i++) {
                safeRow[i] = row[i] == null ? "-" : row[i];
            }

            printRow(safeRow, widths);
        }

        System.out.println();
        System.out.println("Total rows found: " + rows.size());
        System.out.println();
    }

    private static void printRow(String[] values, int[] widths) {
        for (int i = 0; i < values.length; i++) {
            String value = values[i] == null ? "-" : values[i];
            System.out.printf(" %-" + widths[i] + "s |", value);
        }

        System.out.println();
    }

    /*
     * CSV export
     */
    public static void offerExport(
            Scanner s,
            String title,
            List<String> preamble,
            String[] headers,
            List<String[]> rows) {

        System.out.print("Export to CSV? (y/n): ");

        if (s.nextLine().trim().equalsIgnoreCase("y")) {
            export(title, preamble, headers, rows);
        }
    }

    /*
     * For simple reports
     */
    public static void run(
            Connection conn,
            Scanner s,
            String title,
            String sql,
            Object... params) {

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                stmt.setObject(i + 1, params[i]);
            }

            try (ResultSet rs = stmt.executeQuery()) {
                ResultSetMetaData md = rs.getMetaData();
                int n = md.getColumnCount();

                String[] headers = new String[n];

                for (int i = 0; i < n; i++) {
                    headers[i] = md.getColumnLabel(i + 1);
                }

                List<String[]> rows = new ArrayList<>();

                while (rs.next()) {
                    String[] row = new String[n];

                    for (int i = 0; i < n; i++) {
                        String value = rs.getString(i + 1);
                        row[i] = value == null ? "-" : value;
                    }

                    rows.add(row);
                }

                List<String> header = List.of(title);

                printReport(title, header, headers, rows);

                if (!rows.isEmpty()) {
                    offerExport(s, title, header, headers, rows);
                }
            }
        } catch (SQLException e) {
            System.out.println("Could not run report: " + e.getMessage());
        }
    }

    /*
     * CSV file generation in the log folder
     */
    private static void export(
            String title,
            List<String> preamble,
            String[] headers,
            List<String[]> rows) {

        String name = title.replaceAll("[^A-Za-z0-9]+", "_") + "_"
                + LocalDateTime.now().format(
                        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
                + ".csv";

        Path logDirectory = Path.of("log");
        Path file = logDirectory.resolve(name);

        try {
            Files.createDirectories(logDirectory);

            try (PrintWriter out = new PrintWriter(file.toFile(), "UTF-8")) {
                for (String line : preamble) {
                    out.println(csvLine(new String[] { line }));
                }

                out.println();
                out.println(csvLine(headers));

                for (String[] row : rows) {
                    out.println(csvLine(row));
                }
            }

            System.out.println("Saved to " + file);
        } catch (Exception e) {
            System.out.println("Could not write file: " + e.getMessage());
        }
    }

    private static String csvLine(String[] cells) {
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                sb.append(',');
            }

            String value = cells[i] == null ? "" : cells[i];

            sb.append('"')
              .append(value.replace("\"", "\"\""))
              .append('"');
        }

        return sb.toString();
    }
}
