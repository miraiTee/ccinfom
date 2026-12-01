package reports.DeviceReport;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import reports.ReportPrinter;

public class DeviceReport {


    private final Connection conn;
    private Scanner scanner;

    private static final String MEMBER = "Shanric De Leon";
    private static final String[] CSV_HEADERS = {
        "DEVNO", "MFRCODE", "MANUFACTURER", "SERIALNO", "TYPE",
        "ACTIVE", "PERIODS", "POINTS", "TOTAL VOLUME"
    };

    public DeviceReport(Connection conn) {
        this.conn = conn;
    }


    public void run(Scanner scanner) {
        this.scanner = scanner;

        String startDate;
        String endDate;
        String deviceNo;
        String deviceType;
        long minimumPeriods;

        // Get start date
        while (true) {
            System.out.print("Enter start date (YYYY-MM-DD): ");
            startDate = scanner.nextLine().trim();

            try {
                LocalDate.parse(startDate);
                break;
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Please use YYYY-MM-DD.");
            }
        }

        // Get end date
        while (true) {
            System.out.print("Enter end date (YYYY-MM-DD): ");
            endDate = scanner.nextLine().trim();

            try {
                LocalDate end = LocalDate.parse(endDate);
                LocalDate start = LocalDate.parse(startDate);

                if (end.isBefore(start)) {
                    System.out.println("End date cannot be earlier than start date.");
                } else {
                    break;
                }

            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Please use YYYY-MM-DD.");
            }
        }

        // Get optional equipment reference
        System.out.print("Enter equipment reference (leave blank for all): ");
        deviceNo = scanner.nextLine().trim();

        // Get device type
        while (true) {
            System.out.print("Enter device type (Camera/Radar/All): ");
            deviceType = scanner.nextLine().trim();

            if (deviceType.equalsIgnoreCase("Camera")) {
                deviceType = "Camera";
                break;
            } else if (deviceType.equalsIgnoreCase("Radar")) {
                deviceType = "Radar";
                break;
            } else if (deviceType.equalsIgnoreCase("All")) {
                deviceType = "All";
                break;
            } else {
                System.out.println("Invalid choice. Enter Camera, Radar, or All.");
            }
        }

        // Get minimum completed-period count
        while (true) {
            System.out.print("Enter minimum completed periods (0 or greater): ");
            String input = scanner.nextLine().trim();

            try {
                minimumPeriods = Long.parseLong(input);

                if (minimumPeriods < 0) {
                    System.out.println("Minimum periods cannot be negative.");
                } else {
                    break;
                }

            } catch (NumberFormatException e) {
                System.out.println("Invalid number. Please enter a whole number.");
            }
        }

        // Execute the report using the collected inputs
        displayReport(
                startDate,
                endDate,
                deviceNo,
                deviceType,
                minimumPeriods
        );
    }


    public void displayReport(
            String startDate,
            String endDate,
            String deviceNo,
            String deviceType,
            long minimumPeriods) {

        // Handle All device type selection
        if (deviceType.equalsIgnoreCase("All")) {
            deviceType = "";
        }

        String sql =
                "SELECT " +
                        "d.devno, " +
                        "d.mfrcode, " +
                        "m.mfrname, " +
                        "d.serialno, " +
                        "d.devtype, " +
                        "d.active, " +
                        "COUNT(DISTINCT cp.periodno) AS periodcount, " +
                        "COUNT(DISTINCT cp.pointno) AS pointcount, " +
                        "COALESCE(SUM(vc.vehicles), 0) AS totalvolume " +

                        "FROM device d " +

                        "JOIN manufacturer m " +
                        "ON d.mfrcode = m.mfrcode " +

                        "LEFT JOIN countperiod cp " +
                        "ON d.devno = cp.devno " +
                        "AND cp.status = 'Completed' " +
                        "AND cp.method = 'Device' " +
                        "AND cp.startat >= ? " +
                        "AND cp.startat < ?) " +

                        "LEFT JOIN vehcount vc " +
                        "ON cp.periodno = vc.periodno " +

                        "WHERE (? = '' OR d.devno = ?) " +
                        "AND (? = '' OR d.devtype = ?) " +

                        "GROUP BY " +
                        "d.devno, " +
                        "d.mfrcode, " +
                        "m.mfrname, " +
                        "d.serialno, " +
                        "d.devtype, " +
                        "d.active " +

                        "HAVING COUNT(DISTINCT cp.periodno) >= ? " +

                        "ORDER BY periodcount DESC, d.devno ASC";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {

            // Date range
            stmt.setString(1, startDate);
            stmt.setString(2, LocalDate.parse(endDate).plusDays(1).toString());

            // Optional equipment reference filter
            stmt.setString(3, deviceNo);
            stmt.setString(4, deviceNo);

            // Optional device type filter
            stmt.setString(5, deviceType);
            stmt.setString(6, deviceType);

            // Minimum completed periods
            stmt.setLong(7, minimumPeriods);

            try (ResultSet rs = stmt.executeQuery()) {

                // Call for Report Printer
                List<String> header = headerLines(startDate, endDate, deviceNo, deviceType, minimumPeriods);
                List<String[]> csvRows = new ArrayList<>();

                System.out.println(
                        "\n========== DEVICE COUNTING PARTICIPATION REPORT =========="
                );
                System.out.println("Dates (inclusive): " + startDate + " to " + endDate);
                System.out.println("Date basis: period start");
                System.out.println("Equipment: " + (deviceNo.isEmpty() ? "All" : deviceNo));
                System.out.println("Type: " + (deviceType.isEmpty() ? "All" : deviceType));
                System.out.println("Minimum completed periods: " + minimumPeriods);

                for (String line : header) {
                    System.out.println(line);
                }
                System.out.println();

                System.out.printf(
                        "%-8s %-8s %-25s %-15s %-8s %-8s %-10s %-10s %-15s%n",
                        "DEVNO",
                        "MFRCODE",
                        "MANUFACTURER",
                        "SERIALNO",
                        "TYPE",
                        "ACTIVE",
                        "PERIODS",
                        "POINTS",
                        "TOTAL VOLUME"
                );

                System.out.println(
                        "---------------------------------------------------------------------------------------------------------------"
                );

                boolean found = false;
                while (rs.next()) {

                    found = true;
                    System.out.printf(
                            "%-8s %-8s %-25s %-15s %-8s %-8s %-10d %-10d %-15d%n",

                            rs.getString("devno"),
                            rs.getString("mfrcode"),
                            rs.getString("mfrname"),
                            rs.getString("serialno"),
                            rs.getString("devtype"),
                            rs.getInt("active") == 1 ? "Active" : "Inactive",
                            rs.getLong("periodcount"),
                            rs.getLong("pointcount"),
                            rs.getLong("totalvolume")
                    );

                    if (!found) System.out.println("No devices match the report filters.");

                    csvRows.add(new String[] {
                            rs.getString("devno"),
                            rs.getString("mfrcode"),
                            rs.getString("mfrname"),
                            rs.getString("serialno"),
                            rs.getString("devtype"),
                            rs.getInt("active") == 1 ? "Active" : "Inactive",
                            String.valueOf(rs.getLong("periodcount")),
                            String.valueOf(rs.getLong("pointcount")),
                            String.valueOf(rs.getLong("totalvolume"))
                    });
                }

                System.out.println(
                        "---------------------------------------------------------------------------------------------------------------"
                );
                
                if (csvRows.isEmpty()) {
                    System.out.println("No devices match the selected filters.");
                } else {
                    System.out.println("Total rows found: " + csvRows.size());
                    if (scanner != null) {
                        ReportPrinter.offerExport(scanner, "Device Counting Participation",
                                header, CSV_HEADERS, csvRows);
                    }
                }
            }

        } catch (SQLException e) {
            System.out.println("Error generating device report.");
            e.printStackTrace();
        }
    }

    private List<String> headerLines(String startDate, String endDate, String deviceNo,
                                     String deviceType, long minimumPeriods) {
        List<String> h = new ArrayList<>();
        h.add("Member: " + MEMBER);
        h.add("Period: " + startDate + " to " + endDate + " (inclusive)");
        h.add("Date basis: interval start");
        h.add("Equipment reference: " + (deviceNo.isEmpty() ? "Any" : deviceNo));
        h.add("Device type: " + (deviceType.isEmpty() ? "All" : deviceType));
        h.add("Minimum completed periods: " + minimumPeriods);
        return h;
    }
}
