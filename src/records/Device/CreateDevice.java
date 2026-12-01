
package records.Device;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

    public class CreateDevice {

        private final Connection conn;
        private final Scanner scanner;


        public CreateDevice(Connection conn, Scanner scanner){
            this.conn = conn;
            this.scanner = scanner;
        }


        public void run() {

            try {

                // Generate equipment reference
                System.out.println("\n========== CREATE DEVICE ==========");
                String deviceNo;

                while (true) {
                    System.out.print("Enter Equipment Reference: ");
                    deviceNo = scanner.nextLine().trim();

                    if (deviceNo.isEmpty()) {
                        System.out.println("Reference cannot be empty.");
                        continue;
                    }

                    try (PreparedStatement stmt = conn.prepareStatement(
                            "SELECT 1 FROM device WHERE devno = ?")) {
                        stmt.setString(1, deviceNo);
                        try (ResultSet rs = stmt.executeQuery()) {
                            if (!rs.next()) break;
                        }
                    }
                    System.out.println("Reference already used.");
                }

                // Get serial number
                System.out.print("Enter Serial Number: ");
                String serialNo = scanner.nextLine().trim();

                while (serialNo.isEmpty()) {
                    System.out.println("Serial number cannot be empty.");
                    System.out.print("Enter Serial Number: ");
                    serialNo = scanner.nextLine().trim();
                }

                // Display manufacturers
                if (!displayManufacturers()) {
                    System.out.println("No manufacturers available.");
                    return;
                }

                String manufacturerCode;

                while (true) {
                    System.out.print("Enter Manufacturer Code (blank to cancel): ");
                    manufacturerCode = scanner.nextLine().trim();

                    if (manufacturerCode.isEmpty()) return;
                    if (manufacturerExists(manufacturerCode)) break;

                    System.out.println("Invalid manufacturer code.");
                }

                // Get device type
                String deviceType;

                while (true) {

                    System.out.print("Enter Device Type (Camera/Radar): ");
                    deviceType = scanner.nextLine().trim();

                    if (deviceType.equalsIgnoreCase("Camera")) {
                        deviceType = "Camera";
                        break;
                    } else if (deviceType.equalsIgnoreCase("Radar")) {
                        deviceType = "Radar";
                        break;
                    } else {
                        System.out.println("Invalid device type.");
                    }
                }

                // Variables for device-specific information
                double resolution = 0;
                String nightMode = "";

                double frequency = 0;
                double range = 0;

                // Get information depending on device type
                if (deviceType.equals("Camera")) {

                    resolution = getPositiveDouble("Enter Resolution (MP): ");

                    while (true) {

                        System.out.print("Enter Night Mode (None/LowLight/Infrared): ");
                        nightMode = scanner.nextLine().trim();

                        if (nightMode.equalsIgnoreCase("None")) {
                            nightMode = "None";
                            break;
                        } else if (nightMode.equalsIgnoreCase("LowLight")) {
                            nightMode = "LowLight";
                            break;
                        } else if (nightMode.equalsIgnoreCase("Infrared")) {
                            nightMode = "Infrared";
                            break;
                        } else {
                            System.out.println("Invalid night mode.");
                        }
                    }

                } else {

                    frequency = getPositiveDouble("Enter Frequency (GHz): ");
                    range = getPositiveDouble("Enter Detection Range (meters): ");
                }

                // Save device information
                saveDevice(
                        deviceNo,
                        serialNo,
                        manufacturerCode,
                        deviceType,
                        resolution,
                        nightMode,
                        frequency,
                        range
                );

            } catch (SQLException e) {
                System.out.println("Error creating device: " + e.getMessage());
            }
        }



        // Display available manufacturers
        private boolean displayManufacturers() throws SQLException {

            String sql = "SELECT mfrcode, mfrname FROM manufacturer";
            boolean found = false;

            try (PreparedStatement stmt = conn.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {

                System.out.println("\nAvailable Manufacturers:");

                while (rs.next()) {
                    found = true;
                    System.out.println(rs.getString("mfrcode") + " - " +
                            rs.getString("mfrname"));
                }
            }
            return found;
        }



        // Check if manufacturer exists
        private boolean manufacturerExists(String manufacturerCode) throws SQLException {

            String sql = "SELECT mfrcode FROM manufacturer WHERE mfrcode = ?";

            try (PreparedStatement stmt = conn.prepareStatement(sql)) {

                stmt.setString(1, manufacturerCode);

                try (ResultSet rs = stmt.executeQuery()) {
                    return rs.next();
                }
            }
        }



        // Get a positive numerical input
        private double getPositiveDouble(String message) {

            while (true) {

                System.out.print(message);
                String input = scanner.nextLine().trim();

                try {

                    double number = Double.parseDouble(input);

                    if (number > 0 && Double.isFinite(number)) {
                        return number;
                    }

                    System.out.println("Value must be greater than zero.");

                } catch (NumberFormatException e) {
                    System.out.println("Invalid input. Please enter a number.");
                }
            }
        }




        // Insert device information into the database
        private void saveDevice(
                String deviceNo,
                String serialNo,
                String manufacturerCode,
                String deviceType,
                double resolution,
                String nightMode,
                double frequency,
                double range) throws SQLException {

            boolean originalAutoCommit = conn.getAutoCommit();

            try {

                // Start transaction
                conn.setAutoCommit(false);
                try (PreparedStatement stmt = conn.prepareStatement(
                        "SELECT 1 FROM device WHERE mfrcode = ? AND serialno = ?")) {
                    stmt.setString(1, manufacturerCode);
                    stmt.setString(2, serialNo);
                    try (ResultSet rs = stmt.executeQuery()) {
                        if (rs.next()) {
                            System.out.println("That manufacturer already has this serial number.");
                            return;
                        }
                    }
                }

                // Insert common device information
                String deviceSQL =
                        "INSERT INTO device (devno, serialno, mfrcode, devtype, active, revno) " +
                                "VALUES (?, ?, ?, ?, 1, 1)";

                try (PreparedStatement stmt = conn.prepareStatement(deviceSQL)) {

                    stmt.setString(1, deviceNo);
                    stmt.setString(2, serialNo);
                    stmt.setString(3, manufacturerCode);
                    stmt.setString(4, deviceType);

                    stmt.executeUpdate();
                }

                // Insert Camera or Radar information
                if (deviceType.equals("Camera")) {

                    String cameraSQL =
                            "INSERT INTO camera (devno, resmp, nightmod) " +
                                    "VALUES (?, ?, ?)";

                    try (PreparedStatement stmt = conn.prepareStatement(cameraSQL)) {

                        stmt.setString(1, deviceNo);
                        stmt.setDouble(2, resolution);
                        stmt.setString(3, nightMode);

                        stmt.executeUpdate();
                    }

                } else {

                    String radarSQL =
                            "INSERT INTO radar (devno, freqghz, rangem) " +
                                    "VALUES (?, ?, ?)";

                    try (PreparedStatement stmt = conn.prepareStatement(radarSQL)) {

                        stmt.setString(1, deviceNo);
                        stmt.setDouble(2, frequency);
                        stmt.setDouble(3, range);

                        stmt.executeUpdate();
                    }
                }

                // Save both inserts
                conn.commit();

                System.out.println("\nDevice successfully registered!");
                System.out.println("Equipment Reference: " + deviceNo);

            } catch (SQLException e) {

                // Undo changes if something goes wrong
                conn.rollback();

                throw e;

            } finally {

                // Restore original connection setting
                conn.setAutoCommit(originalAutoCommit);
            }
        }




    }
