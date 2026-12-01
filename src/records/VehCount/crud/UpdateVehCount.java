package records.VehCount.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;
import records.CountPeriod.PeriodLock;
import records.CountPeriod.PeriodLock.Rejected;

public class UpdateVehCount {
    private final Connection conn;
    private final Scanner scanner;

    public UpdateVehCount(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    public void run() {
        System.out.println("\n========== UPDATE VEHICLE COUNT ==========");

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

        long currentVehicles;
        long currentRevNo;
        String currentNotes;

        String checkSql = """
                SELECT vc.vehicles, vc.notes, vc.revno, cp.status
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
                    System.out.println("Cannot update records in a Completed period.");
                    return;
                }

                currentVehicles = rs.getLong("vehicles");
                currentNotes = rs.getString("notes");
                currentRevNo = rs.getLong("revno");
            }

        } catch (SQLException e) {
            System.out.println("Error retrieving vehicle-count record: "
                    + e.getMessage());
            return;
        }

        System.out.println("\nCurrent vehicle count: " + currentVehicles);
        System.out.print("Enter new vehicle count: ");

        String input = scanner.nextLine().trim();
        long newVehicles;

        try {
            newVehicles = Long.parseLong(input);

            if (newVehicles < 0 || newVehicles > 4294967295L) {
                System.out.println("Count must be between 0 and 4294967295.");
                return;
            }

        } catch (NumberFormatException e) {
            System.out.println("Invalid vehicle count.");
            return;
        }

        System.out.println("Current notes: "
                + (currentNotes == null ? "-" : currentNotes));
        System.out.print("Enter new notes (leave blank to clear): ");

        String newNotes = scanner.nextLine().trim();

        if (newNotes.length() > 255) {
            System.out.println("Notes cannot exceed 255 characters.");
            return;
        }

        if (newNotes.isEmpty()) {
            newNotes = null;
        }

        updateRecord(periodNo, vehClass, newVehicles,
                newNotes, currentRevNo);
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

    private void updateRecord(String periodNo, String vehClass,
        long vehicles, String notes, long oldRevNo) {

        String sql = """
                UPDATE vehcount
                SET vehicles = ?,
                    notes = ?,
                    revno = revno + 1
                WHERE periodno = ?
                AND vehclass = ?
                AND revno = ?
                """;

        try {
            PeriodLock.inTransaction(conn, () -> {
                // Lock parent before modifying the child record.
                PeriodLock.requireDraft(conn, periodNo);

                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setLong(1, vehicles);
                    ps.setString(2, notes);
                    ps.setString(3, periodNo);
                    ps.setString(4, vehClass);
                    ps.setLong(5, oldRevNo);

                    if (ps.executeUpdate() != 1) {
                        throw new SQLException(
                                "Update failed. The record may have changed."
                        );
                    }
                }
            });

            System.out.println("Vehicle-count record updated successfully.");

        } catch (Rejected e) {
            System.out.println(e.getMessage());

        } catch (SQLException e) {
            System.out.println("Error updating vehicle-count record: "
                    + e.getMessage());
        }
    }
}