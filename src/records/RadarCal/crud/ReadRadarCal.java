package records.RadarCal.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

public class ReadRadarCal {
    private final Connection conn;
    private final Scanner scanner;

    public ReadRadarCal(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    public void viewAllRecords() {
        String sql = """
                SELECT calno, devno, caldate, refdist,
                       reading, result, calby, notes, revno
                FROM radarcal
                ORDER BY caldate DESC, calno
                """;

        System.out.println("\n========== ALL RADAR CALIBRATION RECORDS ==========");

        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            displayRecords(rs);

        } catch (SQLException e) {
            System.out.println("Error retrieving radar calibration records: "
                    + e.getMessage());
        }
    }

    public void searchRecords() {
        System.out.print("\nEnter calibration record number: ");
        String calNo = scanner.nextLine().trim();

        if (calNo.isEmpty()) {
            System.out.println("Calibration number cannot be blank.");
            return;
        }

        String sql = """
                SELECT calno, devno, caldate, refdist,
                       reading, result, calby, notes, revno
                FROM radarcal
                WHERE calno = ?
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, calNo);

            try (ResultSet rs = ps.executeQuery()) {

                if (!rs.isBeforeFirst()) {
                    System.out.println("No matching calibration record found.");
                    return;
                }

                displayRecords(rs);
            }

        } catch (SQLException e) {
            System.out.println("Error searching radar calibration records: "
                    + e.getMessage());
        }
    }

    private void displayRecords(ResultSet rs) throws SQLException {
        int count = 0;

        while (rs.next()) {
            count++;

            System.out.println("\n----------------------------------------");
            System.out.println("Calibration No: "
                    + rs.getString("calno"));
            System.out.println("Radar Device No: "
                    + rs.getString("devno"));
            System.out.println("Calibration Date: "
                    + rs.getDate("caldate"));
            System.out.println("Reference Distance: "
                    + rs.getBigDecimal("refdist"));
            System.out.println("Recorded Reading: "
                    + rs.getBigDecimal("reading"));
            System.out.println("Result: "
                    + rs.getString("result"));
            System.out.println("Calibrated By: "
                    + rs.getString("calby"));
            System.out.println("Notes: "
                    + (rs.getString("notes") == null
                    ? "None" : rs.getString("notes")));
            System.out.println("Revision Number: "
                    + rs.getInt("revno"));
        }

        if (count == 0) {
            System.out.println("No radar calibration records found.");
        } else {
            System.out.println("\nTotal records: " + count);
        }
    }
}
