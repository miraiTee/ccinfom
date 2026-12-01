

package records.Device;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;


    public class ReadDevice {

        private final Connection conn;
        private final Scanner scanner;

        public ReadDevice(Connection conn, Scanner scanner){
            this.conn = conn;
            this.scanner = scanner;
        }

        public void viewAllDevices(){

            displayDevices(getDeviceQuery(), null);
        }


        public void searchDevice(){

            boolean searching = true;

            while (searching){


                System.out.println("\n============ Search Device ============");
                System.out.println("[1] Search by Equipment Reference");
                System.out.println("[2] Search by Serial Number");
                System.out.println("[3] Search by Manufacturer");
                System.out.println("[4] Search by Device Type");
                System.out.println("[5] Search by Activation Status");
                System.out.println("[6] Return");
                System.out.print("Enter choice: ");

                String input = scanner.nextLine().trim();

                int choice;

                try{
                    choice = Integer.parseInt(input);
                } catch(NumberFormatException e){
                    System.out.println("Invalid choice. Enter a number");
                    continue;
                }

                switch (choice){

                    case 1:
                        searchByDeviceNo();
                        break;

                    case 2:
                        searchBySerial();
                        break;

                    case 3:
                        searchByManufacturer();
                        break;

                    case 4:
                        searchByType();
                        break;

                    case 5:
                        searchByStatus();
                        break;

                    case 6:
                        searching = false;
                        break;

                    default:
                        System.out.println("Invalid Choice");
                }

            }

        }




        private void searchByDeviceNo(){

            System.out.print("Enter Equipment Reference: ");
            String deviceNo = scanner.nextLine().trim();

            if(deviceNo.isEmpty()){
                System.out.println("Equipment Reference cannot be empty");
                return;
            }

            String sql = getDeviceQuery() + "WHERE d.devno = ?";

            displayDevices(sql, deviceNo);
        }


        private void searchBySerial(){

            System.out.print("Enter Serial Number: ");
            String serial = scanner.nextLine().trim();

            if(serial.isEmpty()){
                System.out.println("\n Serial Number cannot be empty");
                return;
            }

            String sql = getDeviceQuery() + "WHERE d.serialno LIKE ?";

            displayDevices(sql, "%" + serial + "%");
        }


        private void searchByManufacturer(){

            displayManufacturers();

            System.out.print("\n Enter Manufacturer Code: ");
            String mfrCode = scanner.nextLine().trim();

            if(mfrCode.isEmpty()){
                System.out.println("Manufacture Code cannot be empty");
                return;
            }

            if(!manufacturerExists(mfrCode)){
                System.out.println("Manufacturer not found");
                return;
            }

            String sql = getDeviceQuery() + "WHERE d.mfrcode = ?";
            displayDevices(sql, mfrCode);
        }


        private void searchByType(){

            System.out.println("Available Device Types: ");
            System.out.println("[1] Camera");
            System.out.println("[2] Radar");
            System.out.println("Select Device Type: ");

            String type;

            while (true) {
                String input = scanner.nextLine().trim();

                if (input.equals("1")) {
                    type = "Camera";
                    break;
                } else if (input.equals("2")) {
                    type = "Radar";
                    break;
                }
                System.out.println("Invalid Device Type. Enter 1 or 2.");
            }

            String sql = getDeviceQuery() + "WHERE d.devtype = ?";
            displayDevices(sql, type);
        }

        private void searchByStatus(){

            System.out.println("Available Statuses: ");
            System.out.println("[1] Active");
            System.out.println("[2] Inactive");
            System.out.println("Select Status: ");

            int status;

            while (true) {
                String input = scanner.nextLine().trim();

                if (input.equals("1")) {
                    status = 1;
                    break;
                } else if (input.equals("2")) {
                    status = 0;
                    break;
                }
                System.out.println("Invalid Status. Enter 1 or 2.");
            }

            String sql = getDeviceQuery() + "WHERE d.active = ?";
            displayDevices(sql, status);
        }



        private String getDeviceQuery(){

            return      "SELECT d.devno, d.serialno, d.mfrcode, m.mfrname, " +
                        "d.devtype, d.active, " +
                        "c.resmp, c.nightmod, " +
                        "r.freqghz, r.rangem " +
                        "FROM device d " +
                        "JOIN manufacturer m " +
                        "ON d.mfrcode = m.mfrcode " +
                        "LEFT JOIN camera c " +
                        "ON d.devno = c.devno " +
                        "LEFT JOIN radar r " +
                        "ON d.devno = r.devno ";

        }



        private void displayManufacturers() {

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



        private void displayDevices(String sql, Object value) {

            sql += " ORDER BY m.mfrname, d.serialno, d.devno";

            try (PreparedStatement stmt = conn.prepareStatement(sql)) {

                if (value != null) {
                    stmt.setObject(1, value);
                }

                try (ResultSet rs = stmt.executeQuery()) {
                    if (!displayResults(rs)) {
                        return;
                    }
                }

                System.out.print("Enter Equipment Reference to view periods (blank to skip): ");
                String deviceNo = scanner.nextLine().trim();

                if (deviceNo.isEmpty()) {
                    return;
                }

                String periodSql =
                        "SELECT cp.periodno, cp.pointno, cp.directn, " +
                                "cp.startat, cp.endat, cp.status " +
                                "FROM device d LEFT JOIN countperiod cp ON d.devno = cp.devno " +
                                "WHERE d.devno = ? ORDER BY cp.startat DESC";

                try (PreparedStatement periodStmt = conn.prepareStatement(periodSql)) {
                    periodStmt.setString(1, deviceNo);

                    try (ResultSet rs = periodStmt.executeQuery()) {
                        boolean found = false;

                        while (rs.next()) {
                            found = true;
                            if (rs.getString("periodno") == null) {
                                System.out.println("No count periods.");
                            } else {
                                System.out.println(rs.getString("periodno") + " | " +
                                        rs.getString("pointno") + " | " +
                                        rs.getString("directn") + " | " +
                                        rs.getString("startat") + " to " +
                                        rs.getString("endat") + " | " +
                                        rs.getString("status"));
                            }
                        }

                        if (!found) {
                            System.out.println("Device not found.");
                        }
                    }
                }

            } catch (SQLException e) {
                System.out.println("Error retrieving device records: " + e.getMessage());
            }
        }




        private boolean displayResults(ResultSet rs) throws SQLException {

            System.out.println("\n============ DEVICE RECORDS ============");

            boolean found = false;

            while (rs.next()) {

                found = true;

                String type = rs.getString("devtype");

                System.out.println("------------------------------------");
                System.out.println("Equipment Reference: " + rs.getString("devno"));
                System.out.println("Serial Number: " + rs.getString("serialno"));
                System.out.println("Manufacturer Code: " + rs.getString("mfrcode"));
                System.out.println("Manufacturer: " + rs.getString("mfrname"));
                System.out.println("Device Type: " + type);

                if (rs.getInt("active") == 1) {
                    System.out.println("Status: Active");
                } else {
                    System.out.println("Status: Inactive");
                }

                if (type.equals("Camera")) {

                    System.out.println("Resolution: " +
                            rs.getDouble("resmp") + " MP");

                    System.out.println("Night Mode: " +
                            rs.getString("nightmod"));

                } else if (type.equals("Radar")) {

                    System.out.println("Frequency: " +
                            rs.getDouble("freqghz") + " GHz");

                    System.out.println("Detection Range: " +
                            rs.getDouble("rangem") + " meters");
                }

            }

            if (!found) {
                System.out.println("No device records found.");
            }

            System.out.println("------------------------------------");
            return found;
        }
    }
