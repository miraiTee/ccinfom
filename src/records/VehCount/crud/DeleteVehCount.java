package records.VehCount.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;
import records.CountPeriod.PeriodLock;
import records.CountPeriod.PeriodLock.Rejected;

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
                    "This record cannot be deleted because its period "
                    + "is not in Draft status.");
            return;
        }

        System.out.print("\nAre you sure you want to delete this record? (Y/N): ");
        String confirmation = scanner.nextLine().trim();

        if (!confirmation.equalsIgnoreCase("Y")) {
            System.out.println("Deletion cancelled.");
            return;
        }
        deleteRecord(periodNo, vehClass, oldRevNo);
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

<<<<<<< HEAD
    private void deleteRecord(String periodNo, String vehClass,
            long oldRevNo) {
=======
    private void deleteRecord(String periodNo, String vehClass, long revNo) {
>>>>>>> ce62537 (integrated w/ lock)

        String sql = """
                DELETE FROM vehcount
                WHERE periodno = ?
<<<<<<< HEAD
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
            ps.setString(1, periodNo);
            ps.setString(2, vehClass);
            ps.setLong(3, oldRevNo);
=======
                AND vehclass = ?
                AND revno = ?
                """;

        try {
            PeriodLock.inTransaction(conn, () -> {
                // Lock parent before deleting the child record.
                PeriodLock.requireDraft(conn, periodNo);
>>>>>>> ce62537 (integrated w/ lock)

                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setString(1, periodNo);
                    ps.setString(2, vehClass);
                    ps.setLong(3, revNo);

<<<<<<< HEAD
            if (rowsAffected > 0) {
                System.out.println(
                        "Vehicle-count record deleted successfully.");
            } else {
                System.out.println(
                        "Record was not deleted. It may have been modified "
                        + "by another user or its period is no longer Draft.");
            }
=======
                    if (ps.executeUpdate() != 1) {
                        throw new SQLException(
                                "Deletion failed. The record may have changed."
                        );
                    }
                }
            });

            System.out.println("Vehicle-count record deleted successfully.");

        } catch (Rejected e) {
            System.out.println(e.getMessage());
>>>>>>> ce62537 (integrated w/ lock)

        } catch (SQLException e) {
            System.out.println("Error deleting vehicle-count record: "
                    + e.getMessage());
        }
    }
}
