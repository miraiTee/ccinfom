package reports.VehCountReport;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

public class VehCountReport {

    private final Connection conn;
    private Scanner scanner;

    private static final String MEMBER = "Andrei Corella";

    private static final String[] CSV_HEADERS = {
        "POINTNO",
        "POINT NAME",
        "DIRECTION",
        "VEHICLE CLASS",
        "INTERVAL COUNT",
        "TOTAL VEHICLES",
        "AVERAGE VEHICLES",
        "MAXIMUM VEHICLES"
    };

    /**
     * Constructs the classified vehicle volume report.
     */
    public VehCountReport(Connection conn) {
        this.conn = conn;
    }

    /**
     * Collects and validates the report filters, then generates the report
     */
    public void run(Scanner scanner) {

        this.scanner = scanner;

        String startDate;
        String endDate;
        String pointNo;
        String direction;
        String vehicleClass;
        String method;
        long minimumVehicles;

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
                    System.out.println(
                        "End date cannot be earlier than start date."
                    );
                } else {
                    break;
                }

            } catch (DateTimeParseException e) {
                System.out.println("Invalid date. Please use YYYY-MM-DD.");
            }
        }

        // Get optional point reference
        System.out.print(
            "Enter point reference (leave blank for all): "
        );
        pointNo = scanner.nextLine().trim();

        // Get direction
        while (true) {
            System.out.print(
                "Enter direction (Northbound/Southbound/All): "
            );
            direction = scanner.nextLine().trim();

            if (direction.equalsIgnoreCase("Northbound")) {
                direction = "Northbound";
                break;
            } else if (direction.equalsIgnoreCase("Southbound")) {
                direction = "Southbound";
                break;
            } else if (direction.equalsIgnoreCase("All")) {
                direction = "All";
                break;
            } else {
                System.out.println(
                    "Invalid choice. Enter Northbound, Southbound, or All."
                );
            }
        }

        // Get vehicle class
        while (true) {
            System.out.print(
                "Enter vehicle class "
                + "(Car/Motorcycle/Bus/Jeepney/Truck/Other/All): "
            );

            vehicleClass = scanner.nextLine().trim();

            if (vehicleClass.equalsIgnoreCase("Car")) {
                vehicleClass = "Car";
                break;
            } else if (vehicleClass.equalsIgnoreCase("Motorcycle")) {
                vehicleClass = "Motorcycle";
                break;
            } else if (vehicleClass.equalsIgnoreCase("Bus")) {
                vehicleClass = "Bus";
                break;
            } else if (vehicleClass.equalsIgnoreCase("Jeepney")) {
                vehicleClass = "Jeepney";
                break;
            } else if (vehicleClass.equalsIgnoreCase("Truck")) {
                vehicleClass = "Truck";
                break;
            } else if (vehicleClass.equalsIgnoreCase("Other")) {
                vehicleClass = "Other";
                break;
            } else if (vehicleClass.equalsIgnoreCase("All")) {
                vehicleClass = "All";
                break;
            } else {
                System.out.println(
                    "Invalid vehicle class. Please try again."
                );
            }
        }

        // Get counting method
        while (true) {
            System.out.print("Enter counting method (Manual/Device/All): ");
            method = scanner.nextLine().trim();

            if (method.equalsIgnoreCase("Manual")) {
                method = "Manual";
                break;
            } else if (method.equalsIgnoreCase("Device")) {
                method = "Device";
                break;
            } else if (method.equalsIgnoreCase("All")) {
                method = "All";
                break;
            } else {
                System.out.println(
                    "Invalid choice. Enter Manual, Device, or All."
                );
            }
        }

        // Get minimum total vehicles
        while (true) {
            System.out.print(
                "Enter minimum total vehicles (0 or greater): "
            );

            String input = scanner.nextLine().trim();

            try {
                minimumVehicles = Long.parseLong(input);

                if (minimumVehicles < 0) {
                    System.out.println(
                        "Minimum vehicles cannot be negative."
                    );
                } else {
                    break;
                }

            } catch (NumberFormatException e) {
                System.out.println(
                    "Invalid number. Please enter a whole number."
                );
            }
        }

        // Generate report using collected filters
        displayReport(
            startDate,
            endDate,
            pointNo,
            direction,
            vehicleClass,
            method,
            minimumVehicles
        );
    }

    /**
     * Executes the classified vehicle volume query, displays the results, and offers CSV export.
     */
    public void displayReport(
        String startDate,
        String endDate,
        String pointNo,
        String direction,
        String vehicleClass,
        String method,
        long minimumVehicles
    ) {

        // Convert All selections into empty filters
        if (direction.equalsIgnoreCase("All")) {
            direction = "";
        }

        if (vehicleClass.equalsIgnoreCase("All")) {
            vehicleClass = "";
        }

        if (method.equalsIgnoreCase("All")) {
            method = "";
        }

        String sql =
            "SELECT " +
                "p.pointno, " +
                "p.pointnam, " +
                "cp.directn, " +
                "vc.vehclass, " +
                "COUNT(DISTINCT cp.periodno) AS intervalcount, " +
                "SUM(vc.vehicles) AS totalvehicles, " +
                "AVG(vc.vehicles) AS averagevehicles, " +
                "MAX(vc.vehicles) AS maximumvehicles " +

            "FROM vehcount vc " +

            "JOIN countperiod cp " +
                "ON vc.periodno = cp.periodno " +

            "JOIN `point` p " +
                "ON cp.pointno = p.pointno " +

            "WHERE cp.status = 'Completed' " +
                "AND cp.startat >= ? " +
                "AND cp.startat < DATE_ADD(?, INTERVAL 1 DAY) " +

                "AND (? = '' OR p.pointno = ?) " +
                "AND (? = '' OR cp.directn = ?) " +
                "AND (? = '' OR vc.vehclass = ?) " +
                "AND (? = '' OR cp.method = ?) " +

            "GROUP BY " +
                "p.pointno, " +
                "p.pointnam, " +
                "cp.directn, " +
                "vc.vehclass " +

            "HAVING SUM(vc.vehicles) >= ? " +

            "ORDER BY " +
                "totalvehicles DESC, " +
                "p.pointno ASC, " +
                "cp.directn ASC, " +
                "vc.vehclass ASC";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {

            // Date range
            stmt.setString(1, startDate);
            stmt.setString(2, endDate);

            // Optional point reference
            stmt.setString(3, pointNo);
            stmt.setString(4, pointNo);

            // Direction filter
            stmt.setString(5, direction);
            stmt.setString(6, direction);

            // Vehicle class filter
            stmt.setString(7, vehicleClass);
            stmt.setString(8, vehicleClass);

            // Counting method filter
            stmt.setString(9, method);
            stmt.setString(10, method);

            // Minimum total vehicles
            stmt.setLong(11, minimumVehicles);

            try (ResultSet rs = stmt.executeQuery()) {

                List<String> header = headerLines(
                    startDate,
                    endDate,
                    pointNo,
                    direction,
                    vehicleClass,
                    method,
                    minimumVehicles
                );

                List<String[]> csvRows = new ArrayList<>();

                System.out.println(
                    "\n========== CLASSIFIED VEHICLE VOLUMES REPORT =========="
                );

                for (String line : header) {
                    System.out.println(line);
                }

                System.out.println();

                System.out.printf(
                    "%-12s %-22s %-12s %-12s %-10s %-12s %-12s %-12s%n",
                    "POINT NO",
                    "POINT NAME",
                    "DIRECTION",
                    "CLASS",
                    "INTERVALS",
                    "TOTAL",
                    "AVERAGE",
                    "MAXIMUM"
                );

                System.out.println(
                    "-------------------------------------------------------------------------------------------------------------"
                );

                while (rs.next()) {

                    String resultPointNo = rs.getString("pointno");
                    String pointName = rs.getString("pointnam");
                    String resultDirection = rs.getString("directn");
                    String resultClass = rs.getString("vehclass");

                    long intervalCount =
                        rs.getLong("intervalcount");

                    BigDecimal totalVehicles =
                        rs.getBigDecimal("totalvehicles");

                    BigDecimal averageVehicles =
                        rs.getBigDecimal("averagevehicles");

                    BigDecimal maximumVehicles =
                        rs.getBigDecimal("maximumvehicles");

                    String averageText = averageVehicles
                        .setScale(2, RoundingMode.HALF_UP)
                        .toPlainString();

                    String totalText = totalVehicles.toPlainString();
                    String maximumText = maximumVehicles.toPlainString();

                    // Display report row
                    System.out.printf(
                        "%-12s %-22s %-12s %-12s %-10d %-12s %-12s %-12s%n",
                        resultPointNo,
                        pointName,
                        resultDirection,
                        resultClass,
                        intervalCount,
                        totalText,
                        averageText,
                        maximumText
                    );

                    // Add row to CSV data
                    csvRows.add(new String[] {
                        resultPointNo,
                        pointName,
                        resultDirection,
                        resultClass,
                        String.valueOf(intervalCount),
                        totalText,
                        averageText,
                        maximumText
                    });
                }

                System.out.println(
                    "-------------------------------------------------------------------------------------------------------------"
                );

                if (csvRows.isEmpty()) {
                    System.out.println(
                        "No classified vehicle volume groups match the selected filters."
                    );
                } else {

                    System.out.println(
                        "Total groups found: " + csvRows.size()
                    );

                    if (scanner != null) {
                        ReportPrinter.offerExport(
                            scanner,
                            "Classified Vehicle Volumes",
                            header,
                            CSV_HEADERS,
                            csvRows
                        );
                    }
                }
            }

        } catch (SQLException e) {
            System.out.println(
                "Error generating classified vehicle volume report."
            );
            e.printStackTrace();
        }
    }

    /**
     * Creates the report metadata displayed before the results and included in the exported CSV file.
     */
    private List<String> headerLines(
        String startDate,
        String endDate,
        String pointNo,
        String direction,
        String vehicleClass,
        String method,
        long minimumVehicles
    ) {

        List<String> header = new ArrayList<>();

        header.add("Responsible member: " + MEMBER);
        header.add(
            "Period: " + startDate + " to " + endDate + " (inclusive)"
        );
        header.add("Date basis: counting period start time");
        header.add(
            "Point reference: " +
            (pointNo.isEmpty() ? "All" : pointNo)
        );
        header.add(
            "Direction: " +
            (direction.isEmpty() ? "All" : direction)
        );
        header.add(
            "Vehicle class: " +
            (vehicleClass.isEmpty() ? "All" : vehicleClass)
        );
        header.add(
            "Counting method: " +
            (method.isEmpty() ? "All" : method)
        );
        header.add(
            "Minimum total vehicles: " + minimumVehicles
        );

        return header;
    }
}
