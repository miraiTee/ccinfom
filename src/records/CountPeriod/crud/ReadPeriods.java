package records.CountPeriod.crud;
 
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import records.CountPeriod.Direction;
import records.CountPeriod.Method;
import records.CountPeriod.PeriodNo;
import records.CountPeriod.Status;
 
public class ReadPeriods {
    private final Connection conn;
    private final Scanner s;
 
    private String initPeriodNo;
    private String finalPeriodNo;
    private final List<String> points = new ArrayList<>();
    private Direction direction;
    private LocalDateTime initStartRange;
    private LocalDateTime finalStartRange;
    private Method method;
    private final List<String> devices = new ArrayList<>();
    private Status status;
 
    public ReadPeriods(Connection conn, Scanner s) {
        this.conn = conn;
        this.s = s;
    }
 
    public void run() {
        while (true) {
            menu();
            int choice = readInt("Enter choice: ");
 
            switch (choice) {
                case 1 -> searchPeriod();
                case 2 -> searchPeriods();
                case 0 -> {
                    return;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }
 
    public void menu() {
        System.out.println("\nReading Periods:");
        System.out.println("[ 1 ] Search a Period");
        System.out.println("[ 2 ] Search Multiple Periods");
        System.out.println("[ 0 ] Return to Menu");
    }
 
    private void searchPeriod() {
        System.out.print("Enter Period No. ");
        String input = s.nextLine().trim().toUpperCase();
 
        try {
            PeriodNo periodNo = new PeriodNo(input);
 
            if (!showDetail(periodNo.toString())) {
                System.out.println("No matching period found. "
                        + "This does not mean zero traffic was recorded.");
            }
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid period number: " + e.getMessage());
        } catch (SQLException e) {
            System.out.println("Could not search periods: " + e.getMessage());
        }
    }
 
    private void searchPeriods() {
        clearFilters();
 
        while (true) {
            displayFilters();
            filterMenu();
 
            int choice = readInt("Enter choice: ");
            switch (choice) {
                case 1 -> setPeriodRange();
                case 2 -> setPoints();
                case 3 -> setDirection();
                case 4 -> setStartRange();
                case 5 -> setMethod();
                case 6 -> setDevices();
                case 7 -> setStatus();
                case 8 -> {
                    executeSearch();
                    return;
                }
                case 0 -> {
                    return;
                }
                default -> System.out.println("Invalid choice.");
            }
        }
    }
 
    private void filterMenu() {
        System.out.println("Filters Menu");
        System.out.println("[ 1 ] Filter Range of Periods");
        System.out.println("[ 2 ] Filter Points");
        System.out.println("[ 3 ] Filter Direction");
        System.out.println("[ 4 ] Filter Starting Timestamp");
        System.out.println("[ 5 ] Filter Method");
        System.out.println("[ 6 ] Filter Devices");
        System.out.println("[ 7 ] Filter Status");
        System.out.println("[ 8 ] Search");
        System.out.println("[ 0 ] Cancel");
    }
 
    private void displayFilters() {
        System.out.println("\nCurrent filters:");
        System.out.println("Period range: " + valueOrAny(initPeriodNo) + " to "
                + valueOrAny(finalPeriodNo));
        System.out.println("Points: " + (points.isEmpty() ? "Any" : points));
        System.out.println("Direction: " + valueOrAny(direction));
        System.out.println("Start range: " + valueOrAny(initStartRange) + " to "
                + valueOrAny(finalStartRange));
        System.out.println("Method: " + valueOrAny(method));
        System.out.println("Devices: " + (devices.isEmpty() ? "Any" : devices));
        System.out.println("Status: " + valueOrAny(status));
    }

    private void setPeriodRange() {
        while (true) {
            String first = askPeriodNo("First Period No. (blank for no lower limit): ");
            String last = askPeriodNo("Last Period No. (blank for no upper limit): ");
 
            if (first != null && last != null && first.compareTo(last) > 0) {
                System.out.println("The first period must not come after the last. Try again.");
                continue;
            }
            initPeriodNo = first;
            finalPeriodNo = last;
            return;
        }
    }
 
    // blank = no limit; anything else must be a valid period number
    private String askPeriodNo(String prompt) {
        while (true) {
            System.out.print(prompt);
            String value = blankToNull(s.nextLine());
            if (value == null) {
                return null;
            }
            try {
                return new PeriodNo(value.toUpperCase()).toString();
            } catch (IllegalArgumentException e) {
                System.out.println("Invalid period number: " + e.getMessage());
            }
        }
    }
 
    private void setPoints() {
        try {
            chooseFromList("point", points, getAllPoints());
        } catch (SQLException e) {
            System.out.println("Could not load points: " + e.getMessage());
        }
    }
 
    private void setDevices() {
        try {
            chooseFromList("device", devices, getAllDevices());
        } catch (SQLException e) {
            System.out.println("Could not load devices: " + e.getMessage());
        }
    }
 
    // Only values from the listed set are accepted (case-insensitive). Any unlisted entry
    // re-asks and keeps the previous selection. Blank clears the filter.
    private void chooseFromList(String label, List<String> target, List<String> allowed) {
        if (allowed.isEmpty()) {
            System.out.println("No " + label + "s found.");
            return;
        }
        System.out.println("Available " + label + "s: " + allowed);
 
        while (true) {
            System.out.print("Enter " + label + " references separated by commas (blank to clear): ");
            String input = s.nextLine().trim();
 
            if (input.isEmpty()) {
                target.clear();
                return;
            }
 
            List<String> chosen = new ArrayList<>();
            List<String> invalid = new ArrayList<>();
            for (String token : input.split(",")) {
                String t = token.trim();
                if (t.isEmpty()) {
                    continue;
                }
                String match = allowed.stream()
                        .filter(a -> a.equalsIgnoreCase(t))
                        .findFirst().orElse(null);
                if (match == null) {
                    invalid.add(t);
                } else if (!chosen.contains(match)) {
                    chosen.add(match);
                }
            }
 
            if (!invalid.isEmpty()) {
                System.out.println("Not a listed " + label + ": " + invalid + ". Try again.");
                continue;
            }
 
            target.clear();
            target.addAll(chosen);
            return;
        }
    }
 
    private void setDirection() {
        Direction[] values = Direction.values();
        direction = chooseEnum("direction", values);
    }
 
    private void setStartRange() {
        while (true) {
            LocalDateTime from = readOptionalDateTime(
                    "Start at or after (yyyy-MM-ddTHH:mm, blank for none): ");
            LocalDateTime to = readOptionalDateTime(
                    "Start at or before (yyyy-MM-ddTHH:mm, blank for none): ");
 
            if (from != null && to != null && from.isAfter(to)) {
                System.out.println("The first timestamp must not be after the second. Try again.");
                continue;
            }
            initStartRange = from;
            finalStartRange = to;
            return;
        }
    }
 
    private void setMethod() {
        method = chooseEnum("method", Method.values());
    }
 
    private void setStatus() {
        status = chooseEnum("status", Status.values());
    }
 
    // ------------------------------------------------------------------- search
 
    private void executeSearch() {
        StringBuilder sql = new StringBuilder(
                "SELECT periodno, pointno, directn, startat, endat, method, devno, status "
                + "FROM countperiod WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
 
        if (initPeriodNo != null) {
            sql.append(" AND periodno >= ?");
            params.add(initPeriodNo);
        }
        if (finalPeriodNo != null) {
            sql.append(" AND periodno <= ?");
            params.add(finalPeriodNo);
        }
        appendInFilter(sql, params, "pointno", points);
        if (direction != null) {
            sql.append(" AND directn = ?");
            params.add(direction.name());
        }
        if (initStartRange != null) {
            sql.append(" AND startat >= ?");
            params.add(Timestamp.valueOf(initStartRange));
        }
        if (finalStartRange != null) {
            sql.append(" AND startat <= ?");
            params.add(Timestamp.valueOf(finalStartRange));
        }
        if (method != null) {
            sql.append(" AND method = ?");
            params.add(method.name());
        }
        appendInFilter(sql, params, "devno", devices);
        if (status != null) {
            sql.append(" AND status = ?");
            params.add(status.name());
        }
 
        sql.append(" ORDER BY startat DESC, pointno, directn, periodno");
 
        try (PreparedStatement stmt = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                Object value = params.get(i);
                if (value instanceof Timestamp timestamp) {
                    stmt.setTimestamp(i + 1, timestamp);
                } else {
                    stmt.setObject(i + 1, value);
                }
            }
            offerDetail(displayResults(stmt));
        } catch (SQLException e) {
            System.out.println("Could not search periods: " + e.getMessage());
        }
    }
 
    private void appendInFilter(
            StringBuilder sql,
            List<Object> params,
            String column,
            List<String> values
    ) {
        if (values.isEmpty()) {
            return;
        }
 
        sql.append(" AND ").append(column).append(" IN (");
        sql.append(String.join(", ", java.util.Collections.nCopies(values.size(), "?")));
        sql.append(")");
        params.addAll(values);
    }
 
    // Listing: reference, point, direction, start, exclusive end, method, device, state
    private List<String> displayResults(PreparedStatement stmt) throws SQLException {
        List<String> periodNos = new ArrayList<>();
 
        try (ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                if (periodNos.isEmpty()) {
                    System.out.printf(
                            "%-12s | %-8s | %-12s | %-23s | %-23s | %-10s | %-10s | %s%n",
                            "periodno", "pointno", "directn", "startat", "endat (exclusive)",
                            "method", "devno", "status");
 
                    System.out.println(
                            "-------------|----------|--------------|-------------------------|"
                        + "-------------------------|------------|------------|-----------");
                }
 
                periodNos.add(rs.getString("periodno"));
 
                System.out.printf(
                        "%-12s | %-8s | %-12s | %-23s | %-23s | %-10s | %-10s | %s%n",
                        valueOrDash(rs.getString("periodno")),
                        valueOrDash(rs.getString("pointno")),
                        valueOrDash(rs.getString("directn")),
                        valueOrDash(rs.getString("startat")),
                        valueOrDash(rs.getString("endat")),
                        valueOrDash(rs.getString("method")),
                        valueOrDash(rs.getString("devno")),
                        valueOrDash(rs.getString("status")));
            }
        }
 
        if (periodNos.isEmpty()) {
            System.out.println("No matching periods found. This does not mean zero traffic was recorded.");
        }
 
        return periodNos;
    }
 
    private void offerDetail(List<String> found) throws SQLException {
        if (found.isEmpty()) {
            return;
        }
 
        while (true) {
            System.out.print("Enter a Period No. from the results to open it "
                    + "(blank to skip): ");
            String input = s.nextLine().trim().toUpperCase();
 
            if (input.isEmpty()) {
                return;
            }
            if (found.contains(input)) {
                showDetail(input);
            } else {
                System.out.println("That period is not in the results.");
            }
        }
    }

    private boolean showDetail(String periodNo) throws SQLException {
        String sql = """
                SELECT cp.periodno, cp.pointno, p.pointnam, cp.directn, cp.startat, cp.endat,
                       cp.method, cp.devno, d.devtype, m.mfrname, d.serialno,
                       cp.status, cp.notes, cp.revno
                FROM countperiod cp
                JOIN point p ON p.pointno = cp.pointno
                LEFT JOIN device d ON d.devno = cp.devno
                LEFT JOIN manufacturer m ON m.mfrcode = d.mfrcode
                WHERE cp.periodno = ?
                """;
 
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, periodNo);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return false;
                }
 
                System.out.println("\nPeriod " + valueOrDash(rs.getString("periodno")) + ":");
                System.out.println("  Point:     " + valueOrDash(rs.getString("pointno"))
                        + " - " + valueOrDash(rs.getString("pointnam")));
                System.out.println("  Direction: " + valueOrDash(rs.getString("directn")));
                System.out.println("  Start:     " + valueOrDash(rs.getString("startat")));
                System.out.println("  End:       " + valueOrDash(rs.getString("endat")) + " (exclusive)");
                System.out.println("  Method:    " + valueOrDash(rs.getString("method")));
 
                String devNo = rs.getString("devno");
                System.out.println("  Device:    " + (devNo == null ? "-"
                        : devNo + " - " + rs.getString("devtype") + ", "
                                + rs.getString("mfrname") + ", S/N " + rs.getString("serialno")));
 
                System.out.println("  Status:    " + valueOrDash(rs.getString("status")));
                System.out.println("  Revision:  " + valueOrDash(rs.getString("revno")));
                System.out.println("  Notes:     " + valueOrDash(rs.getString("notes")));
            }
        }
 
        showWorksheet(periodNo);
        return true;
    }
 
    private void showWorksheet(String periodNo) throws SQLException {
        List<String> classes = PeriodRules.allClasses(conn);
        Map<String, String> recorded = new HashMap<>();
 
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT vehclass, vehicles FROM vehcount WHERE periodno = ?")) {
            stmt.setString(1, periodNo);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    recorded.put(rs.getString("vehclass"), rs.getString("vehicles"));
                }
            }
        }
 
        System.out.println("\nCategory worksheet for " + periodNo + ":");
        for (String cls : classes) {
            String v = recorded.get(cls);
            System.out.printf("  %-20s %s%n", cls, recorded.containsKey(cls)
                    ? (v == null ? "NO VALUE" : v) : "MISSING");
        }
    }
 
    private String valueOrDash(String value) {
        return value == null ? "-" : value;
    }
 
    private LocalDateTime readOptionalDateTime(String prompt) {
        while (true) {
            System.out.print(prompt);
            String input = s.nextLine().trim();
 
            if (input.isEmpty()) {
                return null;
            }
 
            try {
                return LocalDateTime.parse(input);
            } catch (DateTimeParseException e) {
                System.out.println("Invalid timestamp. Example: 2026-03-15T09:30");
            }
        }
    }
 
    private <E extends Enum<E>> E chooseEnum(String label, E[] values) {
        while (true) {
            System.out.println("Select " + label + " (0 to clear):");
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
 
    private String blankToNull(String input) {
        String trimmed = input.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
 
    private String valueOrAny(Object value) {
        return value == null ? "Any" : value.toString();
    }
 
    private void clearFilters() {
        initPeriodNo = null;
        finalPeriodNo = null;
        points.clear();
        direction = null;
        initStartRange = null;
        finalStartRange = null;
        method = null;
        devices.clear();
        status = null;
    }
 
    private List<String> getValues(String sql, String column) throws SQLException {
        List<String> values = new ArrayList<>();
 
        try (PreparedStatement stmt = conn.prepareStatement(sql);
            ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                values.add(rs.getString(column));
            }
        }
 
        return values;
    }

    private List<String> getAllPoints() throws SQLException {
        return getValues("SELECT pointno FROM point ORDER BY pointno", "pointno");
    }
 
    private List<String> getAllDevices() throws SQLException {
        return getValues("SELECT devno FROM device ORDER BY devno", "devno");
    }
}