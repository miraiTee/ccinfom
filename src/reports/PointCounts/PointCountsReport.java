package reports.PointCounts;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import reports.ReportPrinter;

/**
 * Report 1: Completed Traffic Counts by Monitoring Point (Member 1).
 * One row per registered point (active or not): distinct Completed periods and total classified vehicles.
 */
public class PointCountsReport {
    private static final String TITLE = "Completed Traffic Counts by Monitoring Point";
    private static final String MEMBER = "Member 1";
    // Accepts 2026-12-1 as well as 2026-12-01
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu-M-d")
            .withResolverStyle(ResolverStyle.STRICT);

    private final Connection conn;
    private Scanner s;

    public PointCountsReport(Connection conn) {
        this.conn = conn;
    }

    public void run(Scanner scanner) throws SQLException {
        this.s = scanner;

        LocalDate from;
        LocalDate to;
        while (true) {
            from = askDate("Start date (yyyy-MM-dd): ");
            to = askDate("End date (yyyy-MM-dd): ");
            if (!from.isAfter(to)) {
                break;
            }
            System.out.println("Start date must not be after end date.");
        }

        String pointNo = askPoint();
        String direction = askDirection();
        long minimum = askMinimum();

        generate(from, to, pointNo, direction, minimum);
    }

    // ------------------------------------------------------------------ inputs

    private LocalDate askDate(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return LocalDate.parse(s.nextLine().trim(), DATE);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Use yyyy-MM-dd, for example 2025-03-31.");
            }
        }
    }

    /** Blank = all points; otherwise it must be a registered point reference. */
    private String askPoint() throws SQLException {
        List<String> refs = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement("SELECT pointno FROM point ORDER BY pointno");
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                refs.add(rs.getString(1));
            }
        }
        System.out.println("Registered points: " + refs);
        while (true) {
            System.out.print("Point reference (blank = all points): ");
            String v = s.nextLine().trim();
            if (v.isEmpty()) {
                return null;
            }
            for (String r : refs) {
                if (r.equalsIgnoreCase(v)) {
                    return r;
                }
            }
            System.out.println("Not a registered point. Pick one from the list, or leave blank.");
        }
    }

    /** Numbered menu mapped to the exact ENUM values; null = All. */
    private String askDirection() {
        while (true) {
            System.out.println("Direction:");
            System.out.println("[ 1 ] Northbound");
            System.out.println("[ 2 ] Southbound");
            System.out.println("[ 3 ] All");
            System.out.print("Enter choice: ");
            String v = s.nextLine().trim();
            if (v.equals("1")) {
                return "Northbound";
            }
            if (v.equals("2")) {
                return "Southbound";
            }
            if (v.equals("3")) {
                return null;
            }
            System.out.println("Enter 1, 2 or 3.");
        }
    }

    private long askMinimum() {
        while (true) {
            System.out.print("Minimum total vehicle count, 0 or more (blank = 0): ");
            String v = s.nextLine().trim();
            if (v.isEmpty()) {
                return 0;
            }
            try {
                long n = Long.parseLong(v);
                if (n >= 0) {
                    return n;
                }
            } catch (NumberFormatException e) {
                // fall through
            }
            System.out.println("Enter a whole number, 0 or greater.");
        }
    }

    // ------------------------------------------------------------------ query and output

    static String buildSql(boolean withDirection, boolean withPoint) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT p.pointno, p.pointnam, ");
        sql.append("COUNT(DISTINCT q.periodno) AS periodcount, ");
        sql.append("COALESCE(SUM(v.vehicles), 0) AS totalvehicles ");
        sql.append("FROM point p ");
        // Filters that define a "qualifying period" sit in the JOIN, so points without any still appear.
        sql.append("LEFT JOIN countperiod q ON q.pointno = p.pointno AND q.status = 'Completed' ");
        sql.append("AND q.startat >= ? AND q.startat < ? ");
        if (withDirection) {
            sql.append("AND q.directn = ? ");
        }
        sql.append("LEFT JOIN vehcount v ON v.periodno = q.periodno ");
        if (withPoint) {
            sql.append("WHERE p.pointno = ? ");
        }
        sql.append("GROUP BY p.pointno, p.pointnam ");
        sql.append("HAVING COALESCE(SUM(v.vehicles), 0) >= ? ");
        sql.append("ORDER BY totalvehicles DESC, p.pointno ASC");
        return sql.toString();
    }

    private void generate(LocalDate from, LocalDate to, String pointNo, String direction, long minimum)
            throws SQLException {
        String sql = buildSql(direction != null, pointNo != null);

        List<String[]> rows = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            int i = 1;
            stmt.setTimestamp(i++, Timestamp.valueOf(from.atStartOfDay()));
            // inclusive end date: everything before midnight at the START of the next day
            stmt.setTimestamp(i++, Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
            if (direction != null) {
                stmt.setString(i++, direction);
            }
            if (pointNo != null) {
                stmt.setString(i++, pointNo);
            }
            stmt.setLong(i, minimum);

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    rows.add(new String[] { rs.getString("pointno"), rs.getString("pointnam"),
                            String.valueOf(rs.getLong("periodcount")), String.valueOf(rs.getLong("totalvehicles")) });
                }
            }
        }

        List<String> header = new ArrayList<>();
        header.add(TITLE);
        header.add("Responsible member: " + MEMBER);
        header.add("Period: " + from + " to " + to + " (inclusive)");
        header.add("Date basis: interval start (an interval starting 23:45 on the end date is included; "
                + "00:00 the next day is not)");
        header.add("Filters: point = " + (pointNo == null ? "All points" : pointNo)
                + ", direction = " + (direction == null ? "All" : direction)
                + ", status = Completed only (Draft excluded)");
        header.add("Minimum total vehicle count: " + minimum);
        header.add("Includes active and inactive points. Counts are whole numbers.");

        System.out.println("\n========== " + TITLE.toUpperCase() + " ==========");
        header.stream().skip(1).forEach(System.out::println);
        System.out.println();

        String fmt = "%-10s | %-30s | %-26s | %s%n";
        System.out.printf(fmt, "pointno", "pointnam", "Completed periods (distinct)", "Total classified vehicles");
        System.out.println("-".repeat(95));
        for (String[] r : rows) {
            System.out.printf(fmt, r[0], r[1], r[2], r[3]);
        }
        System.out.println("-".repeat(95));

        if (rows.isEmpty()) {
            System.out.println("No points match the selected filters and minimum.");
        } else {
            System.out.println("Rows: " + rows.size());
        }
        System.out.println("Note: 0 periods means no Completed period was recorded in the range; it does not prove "
                + "zero traffic. A Completed period whose six classes are all 0 counts as 1 period and 0 vehicles.");
        System.out.println("Note: totals are vehicle boundary crossings recorded at each point, not distinct corridor "
                + "vehicles, and do not measure speed or congestion.");

        if (!rows.isEmpty()) {
            header.add("Totals are boundary crossings, not distinct corridor vehicles; they do not measure speed or congestion.");
            ReportPrinter.offerExport(s, TITLE, header,
                    new String[] { "pointno", "pointnam", "Completed periods (distinct)", "Total classified vehicles" },
                    rows);
        }
    }
}
