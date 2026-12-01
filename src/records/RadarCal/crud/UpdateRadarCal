package records.RadarCal.crud;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

public class UpdateRadarCal {
    private final Connection conn;
    private final Scanner scanner;

    public UpdateRadarCal(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    public void run() {
        System.out.println("\n========== UPDATE RADAR CALIBRATION ==========");

        System.out.print("Enter calibration number to update: ");
        String calNo = scanner.nextLine().trim();

        if (calNo.isEmpty()) {
            System.out.println("Calibration number cannot be blank.");
            return;
        }

        String selectSQL = """
                SELECT devno, caldate, refdist, reading,
                       result, calby, notes, revno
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

                String oldDevNo = rs.getString("devno");
                LocalDate oldCalDate = rs.getDate("caldate").toLocalDate();
                BigDecimal oldRefDist = rs.getBigDecimal("refdist");
                BigDecimal oldReading = rs.getBigDecimal("reading");
                String oldResult = rs.getString("result");
                String oldCalBy = rs.getString("calby");
                String oldNotes = rs.getString("notes");
                int oldRevNo = rs.getInt("revno");

                System.out.println("\nCurrent Record:");
                System.out.println("Radar Device: " + oldDevNo);
                System.out.println("Calibration Date: " + oldCalDate);
                System.out.println("Reference Distance: " + oldRefDist);
                System.out.println("Reading: " + oldReading);
                System.out.println("Result: " + oldResult);
                System.out.println("Calibrated By: " + oldCalBy);
                System.out.println("Notes: "
                        + (oldNotes == null ? "None" : oldNotes));

                System.out.println("\nEnter new values.");
                System.out.println("Press ENTER to retain the current value.");

                String devNo = getRadarDevice(oldDevNo);
                if (devNo == null) return;

                LocalDate calDate = getDate(oldCalDate);
                if (calDate == null) return;

                BigDecimal refDist = getDecimal(
                        "Reference distance", oldRefDist);
                if (refDist == null) return;

                BigDecimal reading = getDecimal(
                        "Recorded reading", oldReading);
                if (reading == null) return;

                String result = getResult(oldResult);
                if (result == null) return;

                String calBy = getText("Calibrated by", oldCalBy);
                if (calBy == null) return;

                String notes = getNotes(oldNotes);

                updateRecord(calNo, devNo, calDate,
                        refDist, reading, result, calBy,
                        notes, oldRevNo);
            }

        } catch (SQLException e) {
            System.out.println("Error retrieving calibration record: "
                    + e.getMessage());
        }
    }

    private String getRadarDevice(String oldValue) {

        System.out.print("Radar device number [" + oldValue + "]: ");
        String input = scanner.nextLine().trim();

        if (input.isEmpty()) {
            return oldValue;
        }

        String sql = "SELECT devno FROM radar WHERE devno = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, input);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return input;
                }
            }

            System.out.println("Radar device does not exist.");
        } catch (SQLException e) {
            System.out.println("Error checking radar device: "
                    + e.getMessage());
        }

        return null;
    }

    private LocalDate getDate(LocalDate oldValue) {
        System.out.print("Calibration date (YYYY-MM-DD) ["
                + oldValue + "]: ");

        String input = scanner.nextLine().trim();

        if (input.isEmpty()) {
            return oldValue;
        }

        try {
            return LocalDate.parse(input);
        } catch (DateTimeParseException e) {
            System.out.println("Invalid date format.");
            return null;
        }
    }

    private BigDecimal getDecimal(String field, BigDecimal oldValue) {
        System.out.print(field + " [" + oldValue + "]: ");
        String input = scanner.nextLine().trim();

        if (input.isEmpty()) {
            return oldValue;
        }

        try {
            BigDecimal value = new BigDecimal(input);

            if (value.compareTo(BigDecimal.ZERO) <= 0
                    || value.compareTo(new BigDecimal("999999.99")) > 0
                    || value.scale() > 2) {
                System.out.println("Enter a positive value "
                        + "with at most two decimal places.");
                return null;
            }

            return value;

        } catch (NumberFormatException e) {
            System.out.println("Invalid decimal value.");
            return null;
        }
    }

    private String getResult(String oldValue) {
        System.out.println("\nCalibration Result:");
        System.out.println("[1] Passed");
        System.out.println("[2] Adjusted");
        System.out.println("[3] Failed");

        System.out.print("Result [" + oldValue + "]: ");
        String input = scanner.nextLine().trim();

        if (input.isEmpty()) {
            return oldValue;
        }

        switch (input) {
            case "1": return "Passed";
            case "2": return "Adjusted";
            case "3": return "Failed";
            default:
                System.out.println("Invalid result selection.");
                return null;
        }
    }

    private String getText(String field, String oldValue) {

        System.out.print(field + " [" + oldValue + "]: ");
        String input = scanner.nextLine().trim();

        if (input.isEmpty()) {
            return oldValue;
        }

        return input;
    }

    private String getNotes(String oldValue) {

        System.out.print("Notes ["
                + (oldValue == null ? "None" : oldValue)
                + "] (enter CLEAR to remove): ");

        String input = scanner.nextLine().trim();

        if (input.equalsIgnoreCase("CLEAR")) {
            return null;
        }

        if (input.isEmpty()) {
            return oldValue;
        }

        return input;
    }

    private void updateRecord(String calNo, String devNo,
            LocalDate calDate, BigDecimal refDist,
            BigDecimal reading, String result,
            String calBy, String notes, int oldRevNo) {

        String sql = """
                UPDATE radarcal
                SET devno = ?, caldate = ?, refdist = ?,
                    reading = ?, result = ?, calby = ?,
                    notes = ?, revno = revno + 1
                WHERE calno = ? AND revno = ?
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, devNo);
            ps.setDate(2, java.sql.Date.valueOf(calDate));
            ps.setBigDecimal(3, refDist);
            ps.setBigDecimal(4, reading);
            ps.setString(5, result);
            ps.setString(6, calBy);
            ps.setString(7, notes);
            ps.setString(8, calNo);
            ps.setInt(9, oldRevNo);

            int rowsAffected = ps.executeUpdate();

            if (rowsAffected > 0) {
                System.out.println(
                        "Radar calibration record updated successfully.");
            } else {
                System.out.println(
                        "Update failed. The record may have been modified "
                        + "by another user.");
            }

        } catch (SQLException e) {
            System.out.println("Error updating calibration record: "
                    + e.getMessage());
        }
    }
}
