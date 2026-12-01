package records.VehCount.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

public class CreateVehCount {

    private final Connection conn;
    private final Scanner scanner;

    private static final String[] VEHICLE_CLASSES = {
        "Car", "Motorcycle", "Bus", "Jeepney", "Truck", "Other"
    };

    public CreateVehCount(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    public void run() {
        System.out.println("\n========== CREATE VEHICLE COUNT ==========");

        String periodNo = selectDraftPeriod();

        if (periodNo == null) {
            return;
        }

        String vehClass = selectVehicleClass();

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

    private String selectDraftPeriod() {
        String sql = """
                SELECT periodno, pointno, directn, startat
                FROM countperiod
                WHERE status = 'Draft'
                ORDER BY startat
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            System.out.println("\nAvailable Draft Periods:");

            int count = 0;

            while (rs.next()) {
                count++;

                System.out.println("[" + count + "] "
                        + rs.getString("periodno")
                        + " | Point: " + rs.getString("pointno")
                        + " | Direction: " + rs.getString("directn")
                        + " | Start: " + rs.getTimestamp("startat"));
            }

            if (count == 0) {
                System.out.println("No Draft periods are available.");
                return null;
            }

            System.out.print("Select a period: ");
            String input = scanner.nextLine().trim();

            int choice;

            try {
                choice = Integer.parseInt(input);
            } catch (NumberFormatException e) {
                System.out.println("Invalid selection.");
                return null;
            }

            if (choice < 1 || choice > count) {
                System.out.println("Invalid selection.");
                return null;
            }

            try (PreparedStatement select = conn.prepareStatement(
                    "SELECT periodno FROM countperiod "
                    + "WHERE status = 'Draft' ORDER BY startat")) {

                try (ResultSet selected = select.executeQuery()) {
                    for (int i = 1; i <= choice; i++) {
                        selected.next();

                        if (i == choice) {
                            return selected.getString("periodno");
                        }
                    }
                }
            }

        } catch (SQLException e) {
            System.out.println("Error retrieving Draft periods: "
                    + e.getMessage());
        }

        return null;
    }

    private String selectVehicleClass() {
        System.out.println("\nAvailable Vehicle Classifications:");

        for (int i = 0; i < VEHICLE_CLASSES.length; i++) {
            System.out.println("[" + (i + 1) + "] " + VEHICLE_CLASSES[i]);
        }

        System.out.print("Select classification: ");
        String input = scanner.nextLine().trim();

        try {
            int choice = Integer.parseInt(input);

            if (choice >= 1 && choice <= VEHICLE_CLASSES.length) {
                return VEHICLE_CLASSES[choice - 1];
            }

        } catch (NumberFormatException e) {
            System.out.println("Invalid input. Enter a number.");
            return null;
        }

        System.out.println("Invalid classification choice.");
        return null;
    }

    private Long getVehicleCount() {
        System.out.print("Enter number of vehicles: ");
        String input = scanner.nextLine().trim();

        try {
            long vehicles = Long.parseLong(input);

            if (vehicles < 0 || vehicles > 4294967295L) {
                System.out.println("Count must be between 0 and 4294967295.");
                return null;
            }

            return vehicles;

        } catch (NumberFormatException e) {
            System.out.println("Invalid vehicle count.");
            return null;
        }
    }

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
                System.out.println("Vehicle-count record created successfully.");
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
