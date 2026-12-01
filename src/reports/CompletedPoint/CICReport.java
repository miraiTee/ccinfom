package reports.CompletedPoint;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Scanner;
import records.CountPeriod.Direction;
import records.CountPeriod.Method;
import reports.ReportPrinter;

/***
 * Member 3 owns this report.
 * It summarizes the extent of recorded completed counting during inclusive user selected dates.
 * Each row represents
 * - one point,
 * - direction,
 * - and method,
 * - and displays the point reference,
 * - current name,
 * - direction,
 * - method,
 * - completed-period count,
 * - and the earliest and latest qualifying interval starts.
 *
 * - The date range is REQUIRED: a report cannot be generated until it is set.
 * - Optional filters are point, direction, method, and a nonnegative
 *   minimum completed-period count.
 * - Filters are chosen from a menu, in any order, and can be changed and the
 *   report re-run without starting over.
 *
 * - Unset point, direction and method impose no corresponding restriction.
 * - The threshold applies to the complete group,
 * - not individual period rows.
 *
 * Only groups with qualifying "Completed" periods appear.
 * Order is period count descending, then point reference, direction, and method.
 * CICReport
 */

public class CICReport {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final String[] CSV_HEADERS = {
        "Point #", "Point Name", "Direction", "Method",
        "CompletedPeriods", "EarliestStart", "LatestStart"
    };

    private static final String ROW_FORMAT =
            " %-8s | %-24s | %-10s | %-7s | %9s | %-16s | %-16s%n";
    private static final int TABLE_WIDTH = 109;

    private final Connection conn;
    private final Scanner s;

    // Required filter: no report without it
    private LocalDate fromDate;
    private LocalDate toDate;

    // Optional filters: empty / null / 0 means no restriction
    private final List<String> points = new ArrayList<>();
    private Direction direction;
    private Method method;
    private int minCount = 0;

    // Results of the last search
    private final ArrayList<CompletedPoint> completedPoints = new ArrayList<>();
    // Same rows as completedPoints, as text, for the screen table and the CSV export
    private final ArrayList<String[]> csvRows = new ArrayList<>();

    public CICReport(Connection conn) {
        this(conn, new Scanner(System.in));
    }

    public CICReport(Connection conn, Scanner s) {
        this.conn = conn;
        this.s = s;
    }

    // ------------------------------------------------------------------ menu

    public void run() {
        resetFilters();

        while (true) {
            displayFilters();
            filterMenu();

            int choice = readInt("Enter choice: ");
            switch (choice) {
                case 1 -> setDateRange();
                case 2 -> setPoints();
                case 3 -> setDirection();
                case 4 -> setMethod();
                case 5 -> setMinCount();
                case 6 -> search();
                case 0 -> {
                    return;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }

    private void filterMenu() {
        System.out.println();
        System.out.println("Completed Interval Coverage");
        System.out.println("[ 1 ] Set Date Range (required)");
        System.out.println("[ 2 ] Filter Points");
        System.out.println("[ 3 ] Filter Direction");
        System.out.println("[ 4 ] Filter Method");
        System.out.println("[ 5 ] Filter Minimum Completed Periods");
        System.out.println("[ 6 ] Generate Report");
        System.out.println("[ 0 ] Return to Menu");
    }

    private void displayFilters() {
        System.out.println();
        System.out.println("Current filters:");
        System.out.println("  Date range  : " + (fromDate == null
                ? "NOT SET (required)"
                : fromDate + " to " + toDate + " (inclusive)"));
        System.out.println("  Points      : " + (points.isEmpty() ? "Any" : points));
        System.out.println("  Direction   : " + valueOrAny(direction));
        System.out.println("  Method      : " + valueOrAny(method));
        System.out.println("  Min periods : " + (minCount > 0 ? String.valueOf(minCount) : "None"));
    }

    private void resetFilters() {
        fromDate = null;
        toDate = null;
        points.clear();
        direction = null;
        method = null;
        minCount = 0;
    }

    // --------------------------------------------------------------- filters

    // Required: both dates must be valid, and the start must not be after the end.
    // Blank cancels and keeps whatever was set before.
    private void setDateRange() {
        System.out.println();
        System.out.println("Date range (inclusive, by interval start). Leave blank to cancel.");

        while (true) {
            LocalDate from = askDate("Start date (yyyy-mm-dd): ");
            if (from == null) {
                return;
            }
            LocalDate to = askDate("End date   (yyyy-mm-dd): ");
            if (to == null) {
                return;
            }

            if (from.isAfter(to)) {
                System.out.println("The start date must not be after the end date. Try again.");
                continue;
            }

            fromDate = from;
            toDate = to;
            return;
        }
    }

    private LocalDate askDate(String prompt) {
        while (true) {
            System.out.print(prompt);
            String input = s.nextLine().trim();

            if (input.isEmpty()) {
                return null;
            }

            try {
                return LocalDate.parse(input);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Use yyyy-mm-dd, for example 2026-03-15.");
            }
        }
    }

    // Numbers from the list or point references, separated by spaces or commas.
    // Any unlisted entry re-asks and keeps the previous selection. Blank clears the filter.
    private void setPoints() {
        List<String> available;
        try {
            available = getCompletedPoints();
        } catch (SQLException e) {
            System.out.println("Could not load points: " + e.getMessage());
            return;
        }

        if (available.isEmpty()) {
            System.out.println("\nNo points with completed periods found.");
            return;
        }

        System.out.println("\nPoints with completed periods:");
        for (int i = 0; i < available.size(); i++) {
            System.out.printf("  [ %d ] %s%n", i + 1, available.get(i));
        }

        while (true) {
            System.out.print("Enter numbers or references, separated by spaces or commas "
                    + "(blank for all points): ");
            String input = s.nextLine().trim();

            if (input.isEmpty()) {
                points.clear();
                return;
            }

            List<String> chosen = new ArrayList<>();
            List<String> invalid = new ArrayList<>();
            for (String token : input.split("[\\s,]+")) {
                String match = matchPoint(token, available);
                if (match == null) {
                    invalid.add(token);
                } else if (!chosen.contains(match)) {
                    chosen.add(match);
                }
            }

            if (!invalid.isEmpty()) {
                System.out.println("Not a listed point: " + invalid + ". Try again.");
                continue;
            }

            points.clear();
            points.addAll(chosen);
            return;
        }
    }

    // An exact point reference always wins over a list number
    private String matchPoint(String token, List<String> available) {
        for (String a : available) {
            if (a.equalsIgnoreCase(token)) {
                return a;
            }
        }
        try {
            int idx = Integer.parseInt(token);
            if (idx >= 1 && idx <= available.size()) {
                return available.get(idx - 1);
            }
        } catch (NumberFormatException e) {
            // not a number, and not a known reference
        }
        return null;
    }

    private void setDirection() {
        direction = chooseEnum("direction", Direction.values());
    }

    private void setMethod() {
        method = chooseEnum("method", Method.values());
    }

    private void setMinCount() {
        while (true) {
            int value = readInt("\nMinimum completed periods per group (0 = no minimum): ");
            if (value >= 0) {
                minCount = value;
                return;
            }
            System.out.println("Enter 0 or a positive whole number.");
        }
    }

    // ---------------------------------------------------------------- report

    private void search() {
        if (fromDate == null || toDate == null) {
            System.out.println("\nThe date range is required. Choose [ 1 ] to set it first.");
            return;
        }

        try {
            generateReport();
            printReport();
        } catch (SQLException e) {
            System.out.println("Failed generating report: " + e.getMessage());
        }
    }

    private void generateReport() throws SQLException {
        completedPoints.clear();
        csvRows.clear();

        StringBuilder sql = new StringBuilder();
        List<Object> params = new ArrayList<>();

        sql.append("SELECT c.pointno, p.pointnam AS pointname, c.directn, c.method, ");
        sql.append("COUNT(c.periodno) AS CompletedPeriods, ");
        sql.append("MIN(c.startat) AS EarliestStart, ");
        sql.append("MAX(c.startat) AS LatestStart ");
        // point name column is pointnam in the current schema
        sql.append("FROM countperiod c JOIN point p ON p.pointno = c.pointno ");
        sql.append("WHERE c.status = 'Completed' ");
        // Interval start decides membership; end date is inclusive
        sql.append("AND c.startat >= ? AND c.startat < ? ");
        params.add(Timestamp.valueOf(fromDate.atStartOfDay()));
        params.add(Timestamp.valueOf(toDate.plusDays(1).atStartOfDay()));

        if (!points.isEmpty()) {
            sql.append("AND c.pointno IN (");
            sql.append(String.join(", ", Collections.nCopies(points.size(), "?")));
            sql.append(") ");
            params.addAll(points);
        }
        if (direction != null) {
            sql.append("AND c.directn = ? ");
            params.add(direction.name());
        }
        if (method != null) {
            sql.append("AND c.method = ? ");
            params.add(method.name());
        }

        sql.append("GROUP BY c.pointno, p.pointnam, c.directn, c.method ");

        // The threshold applies to the whole group, not to single period rows
        if (minCount > 0) {
            sql.append("HAVING COUNT(c.periodno) >= ? ");
            params.add(minCount);
        }

        sql.append("ORDER BY CompletedPeriods DESC, c.pointno, c.directn, c.method");

        try (PreparedStatement stmt = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                Object value = params.get(i);
                if (value instanceof Timestamp timestamp) {
                    stmt.setTimestamp(i + 1, timestamp);
                } else {
                    stmt.setObject(i + 1, value);
                }
            }

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    String pointNo = rs.getString("pointno");
                    String pointName = rs.getString("pointname");
                    String dir = rs.getString("directn");
                    String meth = rs.getString("method");
                    int count = rs.getInt("CompletedPeriods");
                    LocalDateTime earliest = rs.getTimestamp("EarliestStart").toLocalDateTime();
                    LocalDateTime latest = rs.getTimestamp("LatestStart").toLocalDateTime();

                    completedPoints.add(new CompletedPoint(
                            pointNo,
                            pointName,
                            Direction.valueOf(dir),
                            Method.valueOf(meth),
                            count,
                            earliest,
                            latest
                    ));

                    csvRows.add(new String[] {
                        pointNo,
                        pointName,
                        dir,
                        meth,
                        String.valueOf(count),
                        earliest.format(STAMP),
                        latest.format(STAMP)
                    });
                }
            }
        }
    }

    private void printReport() {
        String banner = "=".repeat(TABLE_WIDTH);
        String rule = "-".repeat(TABLE_WIDTH);

        System.out.println();
        System.out.println(banner);
        System.out.println(" Completed Interval Coverage");
        System.out.println(" Member: Mirai Dela Cruz");
        System.out.println(banner);
        System.out.println();

        for (String line : summaryLines()) {
            System.out.println(" " + line);
        }
        System.out.println();

        if (completedPoints.isEmpty()) {
            System.out.println(" No completed periods match the selected dates and filters.");
            return;
        }

        System.out.printf(ROW_FORMAT, "Point #", "Point Name", "Direction", "Method",
                "Completed", "Earliest Start", "Latest Start");
        System.out.println(rule);

        for (String[] row : csvRows) {
            System.out.printf(ROW_FORMAT, row[0], shorten(row[1], 24), row[2], row[3],
                    row[4], row[5], row[6]);
        }

        System.out.println(rule);
        System.out.println(" Total rows found: " + completedPoints.size());
        System.out.println();

        ReportPrinter.offerExport(s, "Completed Interval Coverage", headerLines(), CSV_HEADERS, csvRows);
    }

    // Filter summary lines, shared by the screen header and the exported file
    private List<String> summaryLines() {
        List<String> lines = new ArrayList<>();
        lines.add("Date range: " + fromDate + " to " + toDate + " (inclusive)");
        lines.add("Date basis: interval start");
        lines.add("Points: " + (points.isEmpty() ? "Any" : points));
        lines.add("Direction: " + valueOrAny(direction));
        lines.add("Method: " + valueOrAny(method));
        lines.add("Minimum completed periods: " + (minCount > 0 ? String.valueOf(minCount) : "None"));
        return lines;
    }

    // Same header as the screen, so an exported file is self-describing
    private List<String> headerLines() {
        List<String> h = new ArrayList<>();
        h.add("Completed Interval Coverage");
        h.add("Member: Mirai Dela Cruz");
        h.addAll(summaryLines());
        return h;
    }

    // ------------------------------------------------------------- database

    private List<String> getCompletedPoints() throws SQLException {
        String sql = """
                SELECT DISTINCT pointno
                FROM countperiod
                WHERE status = 'Completed'
                ORDER BY pointno
                """;

        List<String> values = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                values.add(rs.getString("pointno"));
            }
        }
        return values;
    }

    // --------------------------------------------------------------- helpers

    private <E extends Enum<E>> E chooseEnum(String label, E[] values) {
        while (true) {
            System.out.println();
            System.out.println("Select " + label + " (0 = all):");
            for (int i = 0; i < values.length; i++) {
                System.out.println("[ " + (i + 1) + " ] " + values[i]);
            }

            int choice = readInt("Enter choice: ");
            if (choice == 0) {
                return null;
            }
            if (choice >= 1 && choice <= values.length) {
                return values[choice - 1];
            }
            System.out.println("Invalid selection.");
        }
    }

    private int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            String input = s.nextLine().trim();

            try {
                return Integer.parseInt(input);
            } catch (NumberFormatException e) {
                System.out.println("Enter a number.");
            }
        }
    }

    private String valueOrAny(Object value) {
        return value == null ? "Any" : value.toString();
    }

    private String shorten(String text, int max) {
        if (text == null) {
            return "-";
        }
        return text.length() <= max ? text : text.substring(0, max - 3) + "...";
    }
}