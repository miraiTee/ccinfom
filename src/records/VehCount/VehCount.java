
package records.VehCount.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Scanner;

/**
 * Handles the creation of vehicle-count records.
 */
public class CreateVehCount {

    /** Database connection. */
    private final Connection conn;

    /** Scanner for user input. */
    private final Scanner scanner;

    /** Permitted vehicle classifications. */
    private static final String[] VEHICLE_CLASSES = {
        "Car", "Motorcycle", "Bus", "Jeepney", "Truck", "Other"
    };

    /**
     * Constructs the vehicle-count creation handler.
     *
     * @param conn database connection
     * @param scanner shared scanner
     */
    public CreateVehCount(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    /**
     * Executes the vehicle-count creation process.
     */
    public void run() {
        System.out.println("\n========== CREATE VEHICLE COUNT ==========");

        String periodNo = selectDraftPeriod();

        if (periodNo == null) {
            return;
        }

        String vehClass = selectVehicleClass(periodNo);

        if (vehClass == null) {
            return;
        }

        Long vehicles = getVehicleCount();

        if (vehicles == null) {
            return;
        }

        System.out.print("Enter notes (optional): ");
        String notes = scanner.nextLine().trim();

        if (notes.isEmpty()) {
            notes = null;
        }

        saveRecord(periodNo, vehClass, vehicles, notes);
    }

    /**
     * Displays available Draft periods and their related details.
     *
     * @return selected period number, or null if no valid selection exists
     */
    private String selectDraftPeriod() {
        String sql = """
                SELECT
                    cp.periodno,
                    cp.pointno,
                    p.pointnam,
                    p.coverage,
                    cp.directn,
                    cp.startat,
                    cp.endat,
                    cp.method,
                    cp.devno,
                    d.serialno
                FROM countperiod cp
                JOIN point p
                    ON cp.pointno = p.pointno
                LEFT JOIN device d
                    ON cp.devno = d.devno
                WHERE cp.status = 'Draft'
                ORDER BY cp.startat
                """;

        ArrayList<String> periodNumbers = new ArrayList<>();

        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            System.out.println("\nAvailable Draft Periods:");

            while (rs.next()) {
                periodNumbers.add(rs.getString("periodno"));

                System.out.println("\n[" + periodNumbers.size() + "] "
                        + rs.getString("periodno"));

                System.out.println("Point: "
                        + rs.getString("pointno")
                        + " - " + rs.getString("pointnam"));

                System.out.println("Coverage: "
                        + rs.getString("coverage"));

                System.out.println("Direction: "
                        + rs.getString("directn"));

                System.out.println("Start: "
                        + rs.getTimestamp("startat"));

                System.out.println("End: "
                        + rs.getTimestamp("endat"));

                System.out.println("Method: "
                        + rs.getString("method"));

                String deviceNo = rs.getString("devno");

                if (deviceNo != null) {
                    System.out.println("Device: "
                            + deviceNo + " - "
                            + rs.getString("serialno"));
                } else {
                    System.out.println("Device: None");
                }
            }

            if (periodNumbers.isEmpty()) {
                System.out.println("No Draft periods are available.");
                return null;
            }

            System.out.print("\nSelect a period: ");
            String input = scanner.nextLine().trim();

            try {
                int choice = Integer.parseInt(input);

                if (choice >= 1 && choice <= periodNumbers.size()) {
                    return periodNumbers.get(choice - 1);
                }

            } catch (NumberFormatException e) {
                System.out.println("Invalid selection.");
                return null;
            }

            System.out.println("Invalid selection.");

        } catch (SQLException e) {
            System.out.println("Error retrieving Draft periods: "
                    + e.getMessage());
        }

        return null;
    }

    /**
     * Displays only vehicle classifications that have not yet been recorded
     * for the selected period.
     *
     * @param periodNo selected counting period
     * @return selected vehicle classification, or null if none is available
     */
    private String selectVehicleClass(String periodNo) {
        ArrayList<String> existingClasses = new ArrayList<>();
        ArrayList<String> availableClasses = new ArrayList<>();

        String sql = """
                SELECT vehclass
                FROM vehcount
                WHERE periodno = ?
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, periodNo);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    existingClasses.add(rs.getString("vehclass"));
                }
            }

        } catch (SQLException e) {
            System.out.println("Error retrieving existing classifications: "
                    + e.getMessage());
            return null;
        }

        System.out.println("\nVehicle Classifications for " + periodNo + ":");

        for (String vehicleClass : VEHICLE_CLASSES) {
            if (existingClasses.contains(vehicleClass)) {
                System.out.println("[RECORDED] " + vehicleClass);
            } else {
                availableClasses.add(vehicleClass);
                System.out.println("[AVAILABLE] " + vehicleClass);
            }
        }

        if (availableClasses.isEmpty()) {
            System.out.println("\nAll six classifications have already "
                    + "been recorded for this period.");
            return null;
        }

        System.out.println("\nAvailable Classifications:");

        for (int i = 0; i < availableClasses.size(); i++) {
            System.out.println("[" + (i + 1) + "] "
                    + availableClasses.get(i));
        }

        System.out.print("Select classification: ");
        String input = scanner.nextLine().trim();

        try {
            int choice = Integer.parseInt(input);

            if (choice >= 1 && choice <= availableClasses.size()) {
                return availableClasses.get(choice - 1);
            }

        } catch (NumberFormatException e) {
            System.out.println("Invalid input. Enter a number.");
            return null;
        }

        System.out.println("Invalid classification choice.");
        return null;
    }

    /**
     * Gets and validates the vehicle count.
     *
     * @return valid vehicle count, or null if invalid
     */
    private Long getVehicleCount() {
        System.out.print("Enter number of vehicles: ");
        String input = scanner.nextLine().trim();

        try {
            long vehicles = Long.parseLong(input);

            if (vehicles < 0 || vehicles > 4294967295L) {
                System.out.println(
                        "Count must be between 0 and 4294967295.");
                return null;
            }

            return vehicles;

        } catch (NumberFormatException e) {
            System.out.println("Invalid vehicle count.");
            return null;
        }
    }

    /**
     * Saves a new vehicle-count record for a Draft period.
     *
     * @param periodNo selected counting period
     * @param vehClass selected vehicle classification
     * @param vehicles vehicle count
     * @param notes optional notes
     */
    private void saveRecord(String periodNo, String vehClass,
            long vehicles, String notes) {

        String sql = """
                INSERT INTO vehcount
                    (periodno, vehclass, vehicles, notes, revno)
                SELECT ?, ?, ?, ?, 1
                FROM countperiod
                WHERE periodno = ? AND status = 'Draft'
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, periodNo);
            ps.setString(2, vehClass);
            ps.setLong(3, vehicles);
            ps.setString(4, notes);
            ps.setString(5, periodNo);

            int rowsAffected = ps.executeUpdate();

            if (rowsAffected > 0) {
                System.out.println(
                        "Vehicle-count record created successfully.");
            } else {
                System.out.println("Record was not created. "
                        + "The period may no longer be in Draft status.");
            }

        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                System.out.println("A record for this classification "
                        + "already exists in the selected period.");
            } else {
                System.out.println("Error creating vehicle-count record: "
                        + e.getMessage());
            }
        }
    }
}
