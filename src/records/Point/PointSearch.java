package records.Point;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import reports.ReportPrinter;

/**
 * Point Directory: search by reference, name, barangay, landmark, coverage text and status,
 * then open a record. Also used by create/edit/delete as the way to pick a point.
 */
public class PointSearch {
    private static final int PERIOD_PAGE = 25;

    private final Connection conn;
    private final Scanner s;

    private String refQ;
    private String nameQ;
    private String brgyQ;
    private String landmarkQ;
    private String coverageQ;
    private Integer active;      // null = Any
    private int searchesRun = 0;

    public PointSearch(Connection conn, Scanner s) {
        this.conn = conn;
        this.s = s;
    }

    int searchesRun() {
        return searchesRun;
    }

    /**
     * selectMode = false: browse and open records, returns null.
     * selectMode = true: returns the chosen point (freshly loaded, so its revno is current) or null if cancelled.
     */
    public MonitoringPoint run(boolean selectMode) throws SQLException {
        while (true) {
            showFilters();
            System.out.println("[ 1 ] Filter by point reference");
            System.out.println("[ 2 ] Filter by point name");
            System.out.println("[ 3 ] Filter by barangay (code or name)");
            System.out.println("[ 4 ] Filter by landmark");
            System.out.println("[ 5 ] Filter by coverage text");
            System.out.println("[ 6 ] Filter by status (active 1 / 0)");
            System.out.println("[ 7 ] Clear all filters");
            System.out.println("[ 8 ] Search");
            System.out.println("[ 0 ] " + (selectMode ? "Cancel" : "Back"));

            switch (PointInput.askInt(s, "Enter choice: ")) {
                case 1 -> refQ = askFilter("Point reference contains");
                case 2 -> nameQ = askFilter("Point name contains");
                case 3 -> brgyQ = askFilter("Barangay code or name contains");
                case 4 -> landmarkQ = askFilter("Landmark contains");
                case 5 -> coverageQ = askFilter("Coverage text contains");
                case 6 -> active = askActive();
                case 7 -> clearFilters();
                case 8 -> {
                    MonitoringPoint picked = executeSearch(selectMode);
                    if (picked != null) {
                        return picked;
                    }
                }
                case 0 -> {
                    return null;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }

    private String askFilter(String prompt) {
        System.out.print(prompt + " (blank to clear): ");
        String value = PointInput.clean(s.nextLine());
        return value.isEmpty() ? null : value;
    }

    private Integer askActive() {
        System.out.print("Status filter - 1 (active), 0 (inactive), or A for any: ");
        String v = s.nextLine().trim();
        if (v.equals("1")) {
            return 1;
        }
        if (v.equals("0")) {
            return 0;
        }
        if (v.isEmpty() || v.equalsIgnoreCase("A")) {
            return null;
        }
        System.out.println("Not recognised; status filter set to Any.");
        return null;
    }

    private void clearFilters() {
        refQ = nameQ = brgyQ = landmarkQ = coverageQ = null;
        active = null;
    }

    private String filtersText() {
        return "reference~" + orAny(refQ) + ", name~" + orAny(nameQ) + ", barangay~" + orAny(brgyQ)
                + ", landmark~" + orAny(landmarkQ) + ", coverage~" + orAny(coverageQ)
                + ", active=" + (active == null ? "Any" : active);
    }

    private static String orAny(String v) {
        return v == null ? "Any" : "'" + v + "'";
    }

    private void showFilters() {
        System.out.println("\n=== Monitoring Point Search ===");
        System.out.println("Current filters: " + filtersText());
    }

    /** Escape LIKE wildcards so what the operator types is matched literally. */
    private static String like(String text) {
        return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private MonitoringPoint executeSearch(boolean selectMode) throws SQLException {
        StringBuilder sql = new StringBuilder(PointDao.SELECT + "WHERE 1 = 1");
        List<Object> params = new ArrayList<>();

        if (refQ != null) {
            sql.append(" AND p.pointno LIKE ?");
            params.add(like(refQ));
        }
        if (nameQ != null) {
            sql.append(" AND p.pointnam LIKE ?");
            params.add(like(nameQ));
        }
        if (brgyQ != null) {
            sql.append(" AND (p.brgycode LIKE ? OR b.brgyname LIKE ?)");
            params.add(like(brgyQ));
            params.add(like(brgyQ));
        }
        if (landmarkQ != null) {
            sql.append(" AND p.landmark LIKE ?");
            params.add(like(landmarkQ));
        }
        if (coverageQ != null) {
            sql.append(" AND p.coverage LIKE ?");
            params.add(like(coverageQ));
        }
        if (active != null) {
            sql.append(" AND p.active = ?");
            params.add(active);
        }
        sql.append(" ORDER BY p.pointnam ASC, p.pointno ASC");

        List<MonitoringPoint> found = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                stmt.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    found.add(PointDao.map(rs));
                }
            }
        }
        searchesRun++;

        if (found.isEmpty()) {
            System.out.println("\nNo monitoring points match these filters. Loosen or clear a filter and search again.");
            System.out.println("(No match means no registered point fits the filters; it says nothing about traffic.)");
            return null;
        }

        printTable(found);
        System.out.println(found.size() == 1
                ? "1 point matches."
                : found.size() + " points match. Select one by its list number or point reference.");

        if (!selectMode) {
            ReportPrinter.offerExport(s, "Monitoring Point Directory",
                    List.of("Monitoring Point Directory", "Filters: " + filtersText(),
                            "Order: pointnam ASC, pointno ASC"),
                    new String[] { "pointno", "pointnam", "brgycode", "brgyname", "landmark", "coverage", "active" },
                    toCsvRows(found));
        }

        while (true) {
            System.out.print(selectMode
                    ? "Select list number or point reference (blank to change filters): "
                    : "Open list number or point reference (blank to change filters): ");
            String input = s.nextLine().trim();
            if (input.isEmpty()) {
                return null;
            }

            MonitoringPoint chosen = null;
            try {
                int n = Integer.parseInt(input);
                if (n >= 1 && n <= found.size()) {
                    chosen = found.get(n - 1);
                }
            } catch (NumberFormatException e) {
                for (MonitoringPoint p : found) {
                    if (p.pointNo().equalsIgnoreCase(input)) {
                        chosen = p;
                    }
                }
            }
            if (chosen == null) {
                System.out.println("That is not in the results.");
                continue;
            }

            MonitoringPoint fresh = PointDao.find(conn, chosen.pointNo());
            if (fresh == null) {
                System.out.println("That point no longer exists. Search again.");
                return null;
            }
            if (selectMode) {
                return fresh;
            }
            showDetail(fresh);
        }
    }

    private void printTable(List<MonitoringPoint> rows) {
        String fmt = "%-4s | %-8s | %-26s | %-8s | %-18s | %-28s | %-32s | %s%n";
        System.out.println();
        System.out.printf(fmt, "#", "pointno", "pointnam", "brgycode", "brgyname", "landmark",
                "coverage (shortened here)", "active");
        System.out.println("-".repeat(150));
        for (int i = 0; i < rows.size(); i++) {
            MonitoringPoint p = rows.get(i);
            System.out.printf(fmt, i + 1, p.pointNo(), PointInput.cut(p.name(), 26), p.brgyCode(),
                    PointInput.cut(p.brgyName(), 18), PointInput.cut(p.landmark(), 28),
                    PointInput.cut(p.coverage(), 32), p.active());
        }
    }

    private static List<String[]> toCsvRows(List<MonitoringPoint> rows) {
        List<String[]> out = new ArrayList<>();
        for (MonitoringPoint p : rows) {
            out.add(new String[] { p.pointNo(), p.name(), p.brgyCode(), p.brgyName(), p.landmark(),
                    p.coverage(), String.valueOf(p.active()) });
        }
        return out;
    }

    /** Short block used by the edit/delete screens. */
    static void printSummary(MonitoringPoint p) {
        System.out.println("\nPoint reference : " + p.pointNo() + "   (cannot be changed)");
        System.out.println("Name            : " + p.name());
        System.out.println("Barangay        : " + p.brgyCode() + " - " + p.brgyName());
        System.out.println("Landmark        : " + p.landmark());
        System.out.println("Coverage        : " + p.coverage());
        System.out.println("Active          : " + (p.active() == 1 ? "1 (active)" : "0 (inactive)"));
        System.out.println("Revision        : " + p.revNo());
    }

    /** Full record plus the read-only list of count periods that reference this point. */
    public void showDetail(MonitoringPoint p) throws SQLException {
        System.out.println("\n=== Monitoring Point " + p.pointNo() + " ===");
        printSummary(p);

        int total = PointDao.periodCount(conn, p.pointNo());
        System.out.println("\nCount periods referencing this point (read-only): " + total);
        if (total == 0) {
            System.out.println("None. (No periods yet, so this point could be deleted if it was entered in error.)");
            return;
        }

        String sql = "SELECT periodno, directn, startat, status FROM countperiod "
                + "WHERE pointno = ? ORDER BY periodno LIMIT ? OFFSET ?";
        int offset = 0;
        while (offset < total) {
            int before = offset;
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, p.pointNo());
                stmt.setInt(2, PERIOD_PAGE);
                stmt.setInt(3, offset);
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        System.out.printf("  %-12s | %-11s | %-21s | %s%n", rs.getString("periodno"),
                                rs.getString("directn"), rs.getString("startat"), rs.getString("status"));
                        offset++;
                    }
                }
            }
            if (offset == before) {
                return;   // rows disappeared while paging; nothing more to show
            }
            if (offset < total) {
                System.out.print("Showing " + offset + " of " + total + ". Enter for more, or 0 to stop: ");
                if (s.nextLine().trim().equals("0")) {
                    return;
                }
            }
        }
    }
}
