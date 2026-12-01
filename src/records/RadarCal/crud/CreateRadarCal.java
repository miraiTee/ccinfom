package records.RadarCal.crud;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

public class CreateRadarCal {

    private final Connection conn;
    private final Scanner scanner;

    private static final String[] RESULTS = {
        "Passed", "Adjusted", "Failed"
    };

    public CreateRadarCal(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    public void run() {

        System.out.println("\n========== CREATE RADAR CALIBRATION ==========");

        String calNo = getCalibrationNumber();

        if (calNo == null) {
            return;
        }

        String devNo = selectRadarDevice();

        if (devNo == null) {
            return;
        }

        LocalDate calDate = getCalibrationDate();

        if (calDate == null) {
            return;
        }

        BigDecimal refDist = getDecimal("Enter reference distance: ");

        if (refDist == null) {
            return;
        }

        BigDecimal reading = getDecimal("Enter recorded reading: ");

        if (reading == null) {
            return;
        }

        String result = selectResult();

        if (result == null) {
            return;
        }

        System.out.print("Enter name of person who performed calibration: ");
        String calBy = scanner.nextLine().trim();

        if (calBy.isEmpty()) {
            System.out.println("Calibration personnel cannot be blank.");
            return;
        }

        System.out.print("Enter notes (optional): ");
        String notes = scanner.nextLine().trim();

        if (notes.isEmpty()) {
            notes = null;
        }

        saveRecord(calNo, devNo, calDate, refDist,
                reading, result, calBy, notes);
    }

    private String getCalibrationNumber() {

        System.out.print("Enter calibration record number: ");
        String calNo = scanner.nextLine().trim();

        if (calNo.isEmpty() || calNo.length() > 16) {
            System.out.println("Calibration number must contain "
                    + "1 to 16 characters.");
            return null;
        }

        return calNo;
    }

    private String selectRadarDevice() {

        String sql = """
                SELECT r.devno, d.serialno
                FROM radar r
                JOIN device d ON r.devno = d.devno
                ORDER BY r.devno
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            System.out.println("\nAvailable Radar Devices:");

            int count = 0;

            while (rs.next()) {
                count++;

                System.out.println("[" + count + "] "
                        + rs.getString("devno")
                        + " | Serial No: " + rs.getString("serialno"));
            }

            if (count == 0) {
                System.out.println("No radar devices are available.");
                return null;
            }

            System.out.print("Select radar device: ");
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
                    """
                    SELECT r.devno
                    FROM radar r
                    JOIN device d ON r.devno = d.devno
                    ORDER BY r.devno
                    """);
                 ResultSet selected = select.executeQuery()) {

                for (int i = 1; i <= choice; i++) {
                    selected.next();

                    if (i == choice) {
                        return selected.getString("devno");
                    }
                }
            }

        } catch (SQLException e) {
            System.out.println("Error retrieving radar devices: "
                    + e.getMessage());
        }

        return null;
    }

    private LocalDate getCalibrationDate() {

        System.out.print("Enter calibration date (YYYY-MM-DD): ");
        String input = scanner.nextLine().trim();

        try {
            return LocalDate.parse(input);
        } catch (DateTimeParseException e) {
            System.out.println("Invalid date. Use YYYY-MM-DD format.");
            return null;
        }
    }

    private BigDecimal getDecimal(String prompt) {

        System.out.print(prompt);
        String input = scanner.nextLine().trim();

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

    private String selectResult() {

        System.out.println("\nCalibration Result:");

        for (int i = 0; i < RESULTS.length; i++) {
            System.out.println("[" + (i + 1) + "] " + RESULTS[i]);
        }

        System.out.print("Select result: ");
        String input = scanner.nextLine().trim();

        try {
            int choice = Integer.parseInt(input);

            if (choice >= 1 && choice <= RESULTS.length) {
                return RESULTS[choice - 1];
            }

        } catch (NumberFormatException e) {
            System.out.println("Invalid input. Enter a number.");
            return null;
        }

        System.out.println("Invalid result choice.");
        return null;
    }

    private void saveRecord(String calNo, String devNo,
            LocalDate calDate, BigDecimal refDist,
            BigDecimal reading, String result,
            String calBy, String notes) {

        String sql = """
                INSERT INTO radarcal
                    (calno, devno, caldate, refdist,
                     reading, result, calby, notes, revno)
                SELECT ?, ?, ?, ?, ?, ?, ?, ?, 1
                FROM radar
                WHERE devno = ?
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, calNo);
            ps.setString(2, devNo);
            ps.setDate(3, java.sql.Date.valueOf(calDate));
            ps.setBigDecimal(4, refDist);
            ps.setBigDecimal(5, reading);
            ps.setString(6, result);
            ps.setString(7, calBy);
            ps.setString(8, notes);
            ps.setString(9, devNo);

            int rowsAffected = ps.executeUpdate();

            if (rowsAffected > 0) {
                System.out.println(
                        "Radar calibration record created successfully.");
            } else {
                System.out.println(
                        "Record was not created. The selected radar "
                        + "device may no longer exist.");
            }

        } catch (SQLException e) {

            if (e.getErrorCode() == 1062) {
                System.out.println(
                        "A calibration record with this number already exists.");
            } else {
                System.out.println(
                        "Error creating radar calibration record: "
                        + e.getMessage());
            }
        }
    }
}
