package reports.CompletedPoint;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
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
 * - Optional filters are point, 
 * - direction, 
 * - method, 
 * - and a nonnegative minimum completed-period count. 
 * 
 * - Blank point  and All category choices impose no corresponding restriction.
 * - The threshold applies to the complete group,  
 * - not individual period rows. 
 * 
 * Only groups with qualifying "Completed" periods appear. 
 * Order is period count  descending, then point reference, direction, and method. 
 * CICReport
 */

public class CICReport {
    private Scanner s = new Scanner(System.in);

    private ArrayList <CompletedPoint> completedPoints = new ArrayList<>();
    private Connection conn;

    // Date range (inclusive)
    private LocalDate fromDate;
    private LocalDate toDate;

    // Filters
    private ArrayList <String> distinctPoints = new ArrayList<>();
    // An empty filter list means "no restriction" (Blank / All)
    private ArrayList <String> filterDistinctPoints = new ArrayList<>();
    private ArrayList <String> filterDirection = new ArrayList<>();
    private ArrayList <String> filterMethod = new ArrayList<>();
    // if 0, do not filter
    private int filterMinCount = -1;

    // Same rows as completedPoints, as text, for the optional CSV export
    private final ArrayList<String[]> csvRows = new ArrayList<>();
    private static final String[] CSV_HEADERS = {
        "Point #", "Point Name", "Direction", "Method",
        "CompletedPeriods", "EarliestStart", "LatestStart"
    };

    public CICReport(Connection conn){
        this.conn = conn;
    }

    public void run(){
        try{
            generateReport();
            printReport();
        } catch (SQLException e){
            System.out.println("Failed generating report: " + e.getMessage());
        }
    }

    public void checkDistinctPoints() throws SQLException {
        String sql = """ 
        SELECT DISTINCT pointno 
        FROM countperiod 
        WHERE status = 'Completed' 
        ORDER BY pointno 
        """;

        try (PreparedStatement stmt = conn.prepareStatement(sql);
            ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                distinctPoints.add(rs.getString("pointno"));
            }
        }
    }

    public void generateReport() throws SQLException {
        // Reset state so run() can be called more than once
        completedPoints.clear();
        csvRows.clear();
        distinctPoints.clear();
        filterDistinctPoints.clear();
        filterDirection.clear();
        filterMethod.clear();
        filterMinCount = -1;

        checkDistinctPoints();
        filterMenu();


        StringBuilder query =   new StringBuilder();
        query.append("SELECT c.pointno, p.pointnam AS pointname, c.directn, c.method, ");
        query.append("COUNT(c.periodno) AS CompletedPeriods, ");
        query.append("MIN(c.startat) AS EarliestStart, ");
        query.append("MAX(c.startat) AS LatestStart ");
        // point name column is pointnam in the current schema
        query.append("FROM countperiod c JOIN point p ON p.pointno = c.pointno ");
        query.append("WHERE c.status = 'Completed' ");
        // Interval start decides membership; end date is inclusive
        query.append("AND c.startat >= ? AND c.startat < ? ");

        query.append(filterTemplate());
        
        query.append("GROUP BY c.pointno, p.pointnam, c.directn, c.method ");

        if (filterMinCount > 0) {
            query.append(" HAVING COUNT(c.periodno) >= ? ");
        }

        query.append("ORDER BY CompletedPeriods DESC, c.pointno, c.directn, c.method");

        try (PreparedStatement stmt = conn.prepareStatement(query.toString())){
            
            int paramIndex = 1;
            stmt.setTimestamp(paramIndex++, Timestamp.valueOf(fromDate.atStartOfDay()));
            stmt.setTimestamp(paramIndex++, Timestamp.valueOf(toDate.plusDays(1).atStartOfDay()));

            if (!filterDistinctPoints.isEmpty()) {
                for (String p : filterDistinctPoints) stmt.setString(paramIndex++, p);
            }
            if (!filterDirection.isEmpty()) {
                for (String d : filterDirection) stmt.setString(paramIndex++, d);
            }
            if (!filterMethod.isEmpty()) {
                for (String m : filterMethod) stmt.setString(paramIndex++, m);
            }
            if (filterMinCount > 0) {
                stmt.setInt(paramIndex++, filterMinCount);
            }
            
            try (ResultSet rs = stmt.executeQuery()){
                while (rs.next()){
                    completedPoints.add(new CompletedPoint(
                    rs.getString("pointno"),
                    rs.getString("pointname"),
                    Direction.valueOf(rs.getString("directn")),
                    Method.valueOf(rs.getString("method")),
                    rs.getInt("CompletedPeriods"),
                    rs.getTimestamp("EarliestStart").toLocalDateTime(),
                    rs.getTimestamp("LatestStart").toLocalDateTime()
                    ));

                    csvRows.add(new String[] {
                        rs.getString("pointno"),
                        rs.getString("pointname"),
                        rs.getString("directn"),
                        rs.getString("method"),
                        String.valueOf(rs.getInt("CompletedPeriods")),
                        rs.getString("EarliestStart"),
                        rs.getString("LatestStart")
                    });
                }
            }

        }

        System.out.println("Report generated successfully.");
    }

    /*
        Filters:
        - date range
        - points
        - direction
        - method
        - min completed-period count
    */
    public void filterMenu(){

        // Date range
        while (true) {
            fromDate = askDate("Start date (yyyy-mm-dd): ");
            toDate = askDate("End date (yyyy-mm-dd): ");

            if (!fromDate.isAfter(toDate))
                break;

            System.err.println("Start date must not be after end date.");
        }

        // Distinct Pts
        while (true){
            System.out.println("Choose distinct points to analyze (numbers separated by spaces). [ Leave Blank for all pts ]");
            int i = 1;
            for (String distinctPoint : distinctPoints){
                System.out.println("[ " + Integer.toString(i) + " ] " + distinctPoint);
                i += 1;
            }

            String input = s.nextLine().trim();

            // Blank = no restriction
            if (input.isEmpty()){
                filterDistinctPoints.clear();
                break;
            }

            boolean valid = true;
            filterDistinctPoints.clear();
            for (String token : input.split("\\s+")){
                String chosen = null;
                if (distinctPoints.contains(token)) {
                    chosen = token;                       // exact reference always wins
                } else {
                    try {
                        int idx = Integer.parseInt(token);
                        if (idx >= 1 && idx <= distinctPoints.size())
                            chosen = distinctPoints.get(idx - 1);
                    } catch (NumberFormatException e) {
                        // not a number, and not a known reference
                    }
                }

                if (chosen == null){
                    System.err.println("Invalid point: " + token);
                    valid = false;
                    break;
                }
                if (!filterDistinctPoints.contains(chosen))
                    filterDistinctPoints.add(chosen);
            }

            if (valid)
                break;
            filterDistinctPoints.clear();
        }

        // Direction
        while (true) { 
            System.out.println("Choose direction/s to analyze.");
            System.out.println("[ 1 ]: Northbound");
            System.out.println("[ 2 ]: Southbound");   
            System.out.println("[ 3 ]: All");        

            String input = s.nextLine().trim();
            filterDirection.clear();

            if (input.equals("1") || input.equalsIgnoreCase("Northbound"))
                filterDirection.add("Northbound");
            else if (input.equals("2") || input.equalsIgnoreCase("Southbound"))
                filterDirection.add("Southbound");
            else if (input.equals("3") || input.equalsIgnoreCase("All"))
                break; // All = no restriction, leave list empty
            else {
                System.err.println("Invalid Input.");
                continue;
            }

            break;
        }

        // Method
        while (true) { 
            System.out.println("Choose method/s to analyze.");
            System.out.println("[ 1 ]: Manual");
            System.out.println("[ 2 ]: Device");
            System.out.println("[ 3 ]: All");

            String input = s.nextLine().trim();
            filterMethod.clear();

            if (input.equals("1") || input.equalsIgnoreCase("Manual"))
                filterMethod.add("Manual");
            else if (input.equals("2") || input.equalsIgnoreCase("Device"))
                filterMethod.add("Device");
            else if (input.equals("3") || input.equalsIgnoreCase("All"))
                break; // All = no restriction, leave list empty
            else {
                System.err.println("Invalid Input.");
                continue;
            }

            break;
        }

        // Min Count
        while (true) { 
            System.out.println("Choose minimum completed-period count. [ 0 = no minimum ]");

            try {
                filterMinCount = Integer.parseInt(s.nextLine().trim());
                if (filterMinCount >= 0)
                    break;
            } catch (NumberFormatException e){
                // fall through to message below
            }

            filterMinCount = -1;
            System.err.println("Invalid Input. Enter a whole number, 0 or greater.");
        }

    }

    private LocalDate askDate(String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                return LocalDate.parse(s.nextLine().trim());
            } catch (DateTimeParseException e) {
                System.err.println("Invalid date. Use yyyy-mm-dd.");
            }
        }
    }

    public String filterTemplate() {
        StringBuilder filter = new StringBuilder();

        if (!filterDistinctPoints.isEmpty()) {
            filter.append(" AND c.pointno IN (");
            for (int i = 0; i < filterDistinctPoints.size(); i++) {
                filter.append(i == filterDistinctPoints.size() - 1 ? "?" : "?,");
            }
            filter.append(") ");
        }

        if (!filterDirection.isEmpty()) {
            filter.append(" AND c.directn IN (");
            for (int i = 0; i < filterDirection.size(); i++) {
                filter.append(i == filterDirection.size() - 1 ? "?" : "?,");
            }
            filter.append(") ");
        }

        if (!filterMethod.isEmpty()) {
            filter.append(" AND c.method IN (");
            for (int i = 0; i < filterMethod.size(); i++) {
                filter.append(i == filterMethod.size() - 1 ? "?" : "?,");
            }
            filter.append(") ");
        }

        return filter.toString();
    }

    public void printReport() {
        System.out.println("Completed Interval Coverage");
        System.out.println("Member: Mirai Dela Cruz");
        System.out.println("Period: " + fromDate + " to " + toDate + " (inclusive)");
        System.out.println("Date basis: interval start");
        System.out.println("Filters:");
        System.out.println("  Points: " + (filterDistinctPoints.isEmpty() ? "Any" : filterDistinctPoints));
        System.out.println("  Direction: " + (filterDirection.isEmpty() ? "All" : filterDirection.get(0)));
        System.out.println("  Method: " + (filterMethod.isEmpty() ? "All" : filterMethod.get(0)));
        System.out.println("Minimum completed periods: " + filterMinCount);
        System.out.println();

        if (completedPoints.isEmpty()) {
            System.out.println("No completed periods match the selected dates and filters.");
            return;
        }

        System.out.println("Point # | Point Name | Direction | Method | CompletedPeriods | EarliestStart | LatestStart");
        for (CompletedPoint completedPoint : completedPoints) {
            System.out.println(completedPoint);
        }

        System.out.println("Total rows found: " + completedPoints.size());
        System.out.println("Note: earliest and latest starts do not prove every interval between them was recorded.");

        ReportPrinter.offerExport(s, "Completed Interval Coverage", headerLines(), CSV_HEADERS, csvRows);
    }

    // Same header as the screen, so an exported file is self-describing
    private List<String> headerLines() {
        List<String> h = new ArrayList<>();
        h.add("Completed Interval Coverage");
        h.add("Member: Mirai Dela Cruz");
        h.add("Period: " + fromDate + " to " + toDate + " (inclusive)");
        h.add("Date basis: interval start");
        h.add("Points: " + (filterDistinctPoints.isEmpty() ? "Any" : filterDistinctPoints));
        h.add("Direction: " + (filterDirection.isEmpty() ? "All" : filterDirection.get(0)));
        h.add("Method: " + (filterMethod.isEmpty() ? "All" : filterMethod.get(0)));
        h.add("Minimum completed periods: " + filterMinCount);
        h.add("Note: earliest and latest starts do not prove every interval between them was recorded.");
        return h;
    }
}