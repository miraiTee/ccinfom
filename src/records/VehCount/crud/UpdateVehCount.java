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

        System.out.print("Enter vehicle classification: ");
        String vehClass = scanner.nextLine().trim();

        String selectSQL = """
                SELECT
                    vc.periodno,
                    vc.vehclass,
                    vc.vehicles,
                    vc.notes,
                    vc.revno,
                    cp.status,
                    cp.pointno,
                    p.pointnam,
                    p.coverage,
                    cp.directn,
                    cp.startat,
                    cp.endat,
                    cp.method,
                    cp.devno,
                    d.serialno
                FROM vehcount vc
                JOIN countperiod cp
                    ON cp.periodno = vc.periodno
                JOIN point p
                    ON cp.pointno = p.pointno
                LEFT JOIN device d
                    ON cp.devno = d.devno
                WHERE vc.periodno = ?
                    AND vc.vehclass = ?
                """;

        long oldVehicles;
        String oldNotes;
        long oldRevNo;
        String status;

        try (PreparedStatement ps = conn.prepareStatement(selectSQL)) {
            ps.setString(1, periodNo);
            ps.setString(2, vehClass);

            try (ResultSet rs = ps.executeQuery()) {

                if (!rs.next()) {
                    System.out.println("Vehicle-count record not found.");
                    return;
                }

                oldVehicles = rs.getLong("vehicles");
                oldNotes = rs.getString("notes");
                oldRevNo = rs.getLong("revno");
                status = rs.getString("status");

                displayRecord(rs);
            }

        } catch (SQLException e) {
            System.out.println("Error retrieving vehicle-count record: "
                    + e.getMessage());
            return;
        }

        if (!"Draft".equals(status)) {
            System.out.println(
                    "This record cannot be updated because its period "
                    + "is not in Draft status.");
            return;
        }

        System.out.println("\nEnter new values.");
        System.out.println("Press ENTER to keep the current value.");

        System.out.println("Current vehicle count: " + oldVehicles);
        System.out.print("New vehicle count: ");

        String vehicleInput = scanner.nextLine().trim();
        long newVehicles = oldVehicles;

        if (!vehicleInput.isEmpty()) {
            try {
                newVehicles = Long.parseLong(vehicleInput);

                if (newVehicles < 0 || newVehicles > 4294967295L) {
                    System.out.println(
                            "Count must be between 0 and 4294967295.");
                    return;
                }

            } catch (NumberFormatException e) {
                System.out.println("Invalid vehicle count.");
                return;
            }
        }

        System.out.println("Current notes: "
                + (oldNotes == null ? "-" : oldNotes));

        System.out.print("New notes (ENTER to keep, CLEAR to remove): ");
        String notesInput = scanner.nextLine().trim();

        String newNotes = oldNotes;

        if (notesInput.equalsIgnoreCase("CLEAR")) {
            newNotes = null;
        } else if (!notesInput.isEmpty()) {
            newNotes = notesInput;
        }

        updateRecord(
                periodNo,
                vehClass,
                newVehicles,
                newNotes,
                oldRevNo
        );
    }

    private void displayRecord(ResultSet rs) throws SQLException {
        System.out.println("\n========== RECORD DETAILS ==========");

        System.out.println("Period Number: "
                + rs.getString("periodno"));

        System.out.println("Point Number: "
                + rs.getString("pointno"));

        System.out.println("Point Name: "
                + rs.getString("pointnam"));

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

        System.out.println("Status: "
                + rs.getString("status"));

        System.out.println("Vehicle Classification: "
                + rs.getString("vehclass"));

        System.out.println("Vehicle Count: "
                + rs.getLong("vehicles"));

        System.out.println("Revision Number: "
                + rs.getLong("revno"));

        String notes = rs.getString("notes");

        System.out.println("Notes: "
                + (notes == null || notes.isEmpty() ? "-" : notes));

        System.out.println("====================================");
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
                    AND EXISTS (
                        SELECT 1
                        FROM countperiod
                        WHERE countperiod.periodno = vehcount.periodno
                            AND countperiod.status = 'Draft'
                    )
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, vehicles);
            ps.setString(2, notes);
            ps.setString(3, periodNo);
            ps.setString(4, vehClass);
            ps.setLong(5, oldRevNo);

            int rowsAffected = ps.executeUpdate();

            if (rowsAffected > 0) {
                System.out.println(
                        "Vehicle-count record updated successfully.");
            } else {
                System.out.println(
                        "Record was not updated. It may have been modified "
                        + "by another user or its period is no longer Draft.");
            }

        } catch (SQLException e) {
            System.out.println("Error updating vehicle-count record: "
                    + e.getMessage());
        }
    }
}
