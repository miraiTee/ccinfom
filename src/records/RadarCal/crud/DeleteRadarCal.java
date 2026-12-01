package records.RadarCal.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;


public class DeleteRadarCal {
    private final Connection conn;
    private final Scanner scanner;

    public DeleteRadarCal(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    public void run() {
        System.out.println("\n========== DELETE RADAR CALIBRATION ==========");

        System.out.print("Enter calibration number to delete: ");
        String calNo = scanner.nextLine().trim();

        if (calNo.isEmpty()) {
            System.out.println("Calibration number cannot be blank.");
            return;
        }

        String selectSQL = """
                SELECT calno, devno, caldate, refdist,
                       reading, result, calby, notes
                FROM radarcal
                WHERE calno = ?
                """;

        try (PreparedStatement ps = conn.prepareStatement(selectSQL)) {

            ps.setString(1, calNo);

            try (ResultSet rs = ps.executeQuery()) {

                if (!rs.next()) {
                    System.out.println("Calibration record not found.");
                    return;
                }

                System.out.println("\nCalibration Record:");
                System.out.println("Calibration No: " + rs.getString("calno"));
                System.out.println("Radar Device: " + rs.getString("devno"));
                System.out.println("Calibration Date: " + rs.getDate("caldate"));
                System.out.println("Reference Distance: " + rs.getBigDecimal("refdist"));
                System.out.println("Recorded Reading: " + rs.getBigDecimal("reading"));
                System.out.println("Result: " + rs.getString("result"));
                System.out.println("Calibrated By: " + rs.getString("calby"));
                System.out.println("Notes: "
                        + (rs.getString("notes") == null
                        ? "None" : rs.getString("notes")));
            }

        } catch (SQLException e) {
            System.out.println("Error retrieving calibration record: "
                    + e.getMessage());
            return;
        }

        System.out.print("\nAre you sure you want to delete this record? (Y/N): ");
        String confirmation = scanner.nextLine().trim();

        if (!confirmation.equalsIgnoreCase("Y")) {
            System.out.println("Deletion cancelled.");
            return;
        }

        deleteRecord(calNo);
    }

    private void deleteRecord(String calNo) {
        String sql = "DELETE FROM radarcal WHERE calno = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, calNo);

            int rowsAffected = ps.executeUpdate();

            if (rowsAffected > 0) {
                System.out.println(
                        "Radar calibration record deleted successfully.");
            } else {
                System.out.println(
                        "Deletion failed. The record may no longer exist.");
            }

        } catch (SQLException e) {
            System.out.println("Error deleting calibration record: "
                    + e.getMessage());
        }
    }
}
