

package records.Device;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;


    public class UpdateDevice {

        private final Connection conn;
        private final Scanner scanner;

        public UpdateDevice(Connection conn, Scanner scanner){
            this.conn = conn;
            this.scanner = scanner;
        }

        public void run(){
            System.out.println("\n============ Update Device ============");
            System.out.println("Enter Equipment Reference: ");

            String deviceNo = scanner.nextLine().trim();

            if(deviceNo.isEmpty()){
                System.out.println("Equipment Reference cannot be empty");
                return;
            }

            String sql = "SELECT d.serialno, d.mfrcode, d.devtype, d.revno, " +
                         "c.resmp, c.nightmod, r.freqghz, r.rangem " +
                         "FROM device d " +
                         "LEFT JOIN camera c ON d.devno = c.devno " +
                         "LEFT JOIN radar r ON d.devno = r.devno " +
                         "WHERE d.devno = ?";

            try(PreparedStatement stmt = conn.prepareStatement(sql)){

                stmt.setString(1, deviceNo);

                try (ResultSet rs = stmt.executeQuery()){
                    if(!rs.next()){
                        System.out.println("Device Not Found");
                        return;
                    }

                    String currentSerial = rs.getString("serialno");
                    String currentMfr = rs.getString("mfrcode");
                    String deviceType = rs.getString("devtype");
                    long loadedRevno = rs.getLong("revno");

                    System.out.println("\nCurrent Device Details: ");
                    System.out.println("Serial Number: " + currentSerial);
                    System.out.println("Manufacturer COde: " + currentMfr);
                    System.out.println("Device Type: " + deviceType);
                    System.out.println("Rev no: " + loadedRevno);

                    String newSerial = currentSerial;
                    String newMfr = currentMfr;

                    System.out.println("New Serial Number (Enter to keep current): ");
                    String input = scanner.nextLine().trim();

                    if(!input.isEmpty()){
                        newSerial = input;
                    }

                    displayManufacturers();

                    while(true){
                        System.out.print("New Manufacturer Code (Enter to keep current): ");
                        input = scanner.nextLine().trim();

                        if(input.isEmpty()){
                            break;
                        }

                        if(manufacturerExists(input)){
                            newMfr = input;
                            break;
                        }

                        System.out.println("Manufacturer code does not exist. Try again");
                    }

                    String oldMfrName = "";

                    try (PreparedStatement nameStmt = conn.prepareStatement(
                            "SELECT mfrname FROM manufacturer WHERE mfrcode = ?")) {
                        nameStmt.setString(1, newMfr);
                        try (ResultSet nameRs = nameStmt.executeQuery()) {
                            if (nameRs.next()) oldMfrName = nameRs.getString("mfrname");
                        }
                    }

                    System.out.print("Correct name of " + oldMfrName +
                            " for all its devices (Enter to keep): ");
                    String newMfrName = scanner.nextLine().trim();

                    double newResolution = 0;
                    double newFrequency = 0;
                    double newRange = 0;
                    String newNightMode = "";

                    if(deviceType.equals("Camera")){

                        double currentResolution = rs.getDouble("resmp");
                        String currentNightMode = rs.getString("nightmod");

                        System.out.println("Current Resolution: " + currentResolution);
                        System.out.println("New Resolution (Enter to keep current): ");

                        newResolution = getPositiveDoubleOrCurrent(scanner.nextLine(), currentResolution);

                        System.out.println("Curent Night Mode: " + currentNightMode);

                        while(true){
                            System.out.print("New Night Mode (None, LowLight, Infrared / Enter to keep Current): ");
                            input = scanner.nextLine().trim();

                            if (input.isEmpty()) {

                                newNightMode = currentNightMode;
                                break;
                            }
                            for (String mode : new String[]{"None", "LowLight", "Infrared"}) {
                                if (mode.equalsIgnoreCase(input)) newNightMode = mode;
                            }
                            if (!newNightMode.isEmpty()) break;

                            System.out.println("Invalid night mode. Try again");
                        }

                    }

                    else if(deviceType.equals("Radar")){
                        double currentFrequency = rs.getDouble("freqghz");
                        double currentRange = rs.getDouble("rangem");

                        System.out.println("Current Frequency: " + currentFrequency);
                        System.out.println("New Frequency (Enter to keep current): ");

                        newFrequency = getPositiveDoubleOrCurrent(scanner.nextLine(), currentFrequency);

                        System.out.println("Current Detection Range: " + currentRange);
                        System.out.print("New Detection Range (Enter to keep current): ");

                        newRange = getPositiveDoubleOrCurrent(scanner.nextLine(), currentRange);
                    }

                    updateDevice(
                            deviceNo,
                            newSerial,
                            newMfr,
                            deviceType,
                            newResolution,
                            newNightMode,
                            newFrequency,
                            newRange,
                            loadedRevno,
                            oldMfrName,
                            newMfrName
                    );
                }
            }catch (SQLException e){
                System.out.println("Error retrieving device: " + e.getMessage());
            }
        }

        private void displayManufacturers(){

            String sql = "SELECT mfrcode, mfrname FROM manufacturer";

            try (PreparedStatement stmt = conn.prepareStatement(sql);
                 ResultSet rs = stmt.executeQuery()) {

                System.out.println("\nAvailable Manufacturers:");

                while (rs.next()) {
                    System.out.println(
                            rs.getString("mfrcode") + " - " +
                                    rs.getString("mfrname")
                    );
                }

            } catch (SQLException e) {
                System.out.println("Error retrieving manufacturers: " + e.getMessage());
            }

        }

        private boolean manufacturerExists(String mfrCode) {

            String sql = "SELECT mfrcode FROM manufacturer WHERE mfrcode = ?";

            try (PreparedStatement stmt = conn.prepareStatement(sql)) {

                stmt.setString(1, mfrCode);

                try (ResultSet rs = stmt.executeQuery()) {
                    return rs.next();
                }

            } catch (SQLException e) {
                System.out.println("Error checking manufacturer: " + e.getMessage());
                return false;
            }
        }

        private double getPositiveDoubleOrCurrent(String input, double currentValue) {

            while (true) {

                if (input.trim().isEmpty()) {
                    return currentValue;
                }

                try {
                    double value = Double.parseDouble(input.trim());

                    if (value > 0 && Double.isFinite(value)) {
                        return value;
                    }

                } catch (NumberFormatException e) {
                    // Invalid number; ask again below.
                }

                System.out.println("Please enter a valid positive number.");
                System.out.print("Enter value: ");
                input = scanner.nextLine();
            }
        }

        private void updateDevice(
                String deviceNo,
                String serial,
                String mfrCode,
                String deviceType,
                double resolution,
                String nightMode,
                double frequency,
                double range,
                long loadedRevno,
                String oldMfrName,
                String newMfrName) {

            String deviceSQL =
                    "UPDATE device SET serialno = ?, mfrcode = ?, " +
                            "revno = revno + 1 WHERE devno = ? AND revno = ?";

            String cameraSQL =
                    "UPDATE camera SET resmp = ?, nightmod = ? WHERE devno = ?";

            String radarSQL =
                    "UPDATE radar SET freqghz = ?, rangem = ? WHERE devno = ?";

            try {

                boolean originalAutoCommit = conn.getAutoCommit();
                conn.setAutoCommit(false);

                try {

                    try (PreparedStatement stmt = conn.prepareStatement(
                            "SELECT 1 FROM device WHERE mfrcode = ? AND serialno = ? AND devno <> ?")) {
                        stmt.setString(1, mfrCode);
                        stmt.setString(2, serial);
                        stmt.setString(3, deviceNo);
                        try (ResultSet rs = stmt.executeQuery()) {
                            if (rs.next()) {
                                System.out.println("That manufacturer already has this serial number.");
                                return;
                            }
                        }
                    }

                    try (PreparedStatement stmt = conn.prepareStatement(deviceSQL)) {
                        stmt.setString(1, serial);
                        stmt.setString(2, mfrCode);
                        stmt.setString(3, deviceNo);
                        stmt.setLong(4, loadedRevno);

                        if (stmt.executeUpdate() != 1) {
                            conn.rollback();
                            System.out.println("Record was changed. Reload and try again.");
                            return;
                        }
                    }

                    if (!newMfrName.isEmpty()) {
                        try (PreparedStatement stmt = conn.prepareStatement(
                                "UPDATE manufacturer SET mfrname = ? " +
                                        "WHERE mfrcode = ? AND mfrname = ?")) {
                            stmt.setString(1, newMfrName);
                            stmt.setString(2, mfrCode);
                            stmt.setString(3, oldMfrName);

                            if (stmt.executeUpdate() != 1) {
                                conn.rollback();
                                System.out.println("Manufacturer was changed. Try again.");
                                return;
                            }
                        }
                    }

                    if (deviceType.equals("Camera")) {

                        try (PreparedStatement stmt = conn.prepareStatement(cameraSQL)) {

                            stmt.setDouble(1, resolution);
                            stmt.setString(2, nightMode);
                            stmt.setString(3, deviceNo);

                            stmt.executeUpdate();
                        }
                    }

                    else if (deviceType.equals("Radar")) {

                        try (PreparedStatement stmt = conn.prepareStatement(radarSQL)) {

                            stmt.setDouble(1, frequency);
                            stmt.setDouble(2, range);
                            stmt.setString(3, deviceNo);

                            stmt.executeUpdate();
                        }
                    }

                    conn.commit();
                    System.out.println("\nDevice updated successfully.");

                } catch (SQLException e) {

                    conn.rollback();
                    System.out.println("Update failed. Changes were rolled back.");
                    System.out.println("Reason: " + e.getMessage());

                } finally {
                    conn.setAutoCommit(originalAutoCommit);
                }

            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
            }
        }


    }
