
package reports.DeviceReport;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

public class DeviceReport {


    private final Connection conn;

    public DeviceReport(Connection conn) {
        this.conn = conn;
    }


    public void run(Scanner scanner) {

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

                        "FROM DEVICE d " +

                        "JOIN MANUFACTURER m " +
                        "ON d.mfrcode = m.mfrcode " +

                        "LEFT JOIN COUNTPERIOD cp " +
                        "ON d.devno = cp.devno " +
                        "AND cp.status = 'Completed' " +
                        "AND cp.method = 'Device' " +
                        "AND cp.startat >= ? " +
                        "AND cp.startat < DATE_ADD(?, INTERVAL 1 DAY) " +

                        "LEFT JOIN VEHCOUNT vc " +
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
            stmt.setString(2, endDate);

            // Optional equipment reference filter
            stmt.setString(3, deviceNo);
            stmt.setString(4, deviceNo);

            // Optional device type filter
            stmt.setString(5, deviceType);
            stmt.setString(6, deviceType);

            // Minimum completed periods
            stmt.setLong(7, minimumPeriods);

            try (ResultSet rs = stmt.executeQuery()) {

                System.out.println(
                        "\n========== DEVICE COUNTING PARTICIPATION REPORT =========="
                );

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

                while (rs.next()) {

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
                }

                System.out.println(
                        "---------------------------------------------------------------------------------------------------------------"
                );
            }

        } catch (SQLException e) {
            System.out.println("Error generating device report.");
            e.printStackTrace();
        }
    }
}
