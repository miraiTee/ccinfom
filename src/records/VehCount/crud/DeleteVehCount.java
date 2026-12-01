package records.VehCount.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

public class DeleteVehCount {
    private final Connection conn;
    private final Scanner scanner;

    public DeleteVehCount(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    public void run() {
        System.out.println("\n========== DELETE VEHICLE COUNT ==========");

        System.out.print("Enter period number: ");
        String periodNo = scanner.nextLine().trim();

        if (periodNo.isEmpty()) {
            System.out.println("Period number cannot be empty.");
            return;
        }

        String vehClass = selectVehicleClass();

        if (vehClass == null) {
            return;
        }

        long vehicles;
        long revNo;

        String checkSql = """
                SELECT vc.vehicles, vc.revno, cp.status
                FROM vehcount vc
                JOIN countperiod cp ON cp.periodno = vc.periodno
                WHERE vc.periodno = ? AND vc.vehclass = ?
                """;

        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            ps.setString(1, periodNo);
            ps.setString(2, vehClass);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    System.out.println("Vehicle-count record not found.");
                    return;
                }

                if (!rs.getString("status").equals("Draft")) {
                    System.out.println("Cannot delete records in a Completed period.");
                    return;
                }

                vehicles = rs.getLong("vehicles");
                revNo = rs.getLong("revno");
            }

        } catch (SQLException e) {
            System.out.println("Error retrieving vehicle-count record: "
                    + e.getMessage());
            return;
        }

        System.out.println("\nRecord to delete:");
        System.out.println("Period Number: " + periodNo);
        System.out.println("Classification: " + vehClass);
        System.out.println("Vehicle Count: " + vehicles);

        System.out.print("\nAre you sure you want to delete this record? (Y/N): ");
        String confirmation = scanner.nextLine().trim();

        if (!confirmation.equalsIgnoreCase("Y")) {
            System.out.println("Deletion cancelled.");
            return;
        }

        deleteRecord(periodNo, vehClass, revNo);
    }

    private String selectVehicleClass() {
        String[] classes = {
            "Car", "Motorcycle", "Bus", "Jeepney", "Truck", "Other"
        };

        System.out.println("\nVehicle Classifications:");

        for (int i = 0; i < classes.length; i++) {
            System.out.println("[" + (i + 1) + "] " + classes[i]);
        }

        System.out.print("Select classification: ");
        String input = scanner.nextLine().trim();

        try {
            int choice = Integer.parseInt(input);

            if (choice >= 1 && choice <= classes.length) {
                return classes[choice - 1];
            }

        } catch (NumberFormatException e) {
            System.out.println("Invalid input.");
            return null;
        }

        System.out.println("Invalid classification.");
        return null;
    }

    private void deleteRecord(String periodNo, String vehClass, long revNo) {
        String sql = """
                DELETE vc
                FROM vehcount vc
                JOIN countperiod cp ON cp.periodno = vc.periodno
                WHERE vc.periodno = ?
                  AND vc.vehclass = ?
                  AND vc.revno = ?
                  AND cp.status = 'Draft'
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, periodNo);
            ps.setString(2, vehClass);
            ps.setLong(3, revNo);

            int rowsAffected = ps.executeUpdate();

            if (rowsAffected > 0) {
                System.out.println("Vehicle-count record deleted successfully.");
            } else {
                System.out.println("Deletion failed. The period may have been "
                        + "completed or the record may have changed.");
            }

        } catch (SQLException e) {
            System.out.println("Error deleting vehicle-count record: "
                    + e.getMessage());
        }
    }
}