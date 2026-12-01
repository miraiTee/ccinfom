

package records.Device;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

    public class DeleteDevice {

        private final Connection conn;
        private final Scanner scanner;

        public DeleteDevice(Connection conn, Scanner scanner) {
            this.conn = conn;
            this.scanner = scanner;
        }

        public void run() {

            System.out.println("\n============ Deactivate Device ============");
            System.out.print("Enter Equipment Reference: ");

            String deviceNo = scanner.nextLine().trim();

            if (deviceNo.isEmpty()) {
                System.out.println("Equipment Reference cannot be empty.");
                return;
            }

            String sql =
                    "SELECT devno, serialno, devtype, active " +
                            "FROM DEVICE WHERE devno = ?";

            try (PreparedStatement stmt = conn.prepareStatement(sql)) {

                stmt.setString(1, deviceNo);

                try (ResultSet rs = stmt.executeQuery()) {

                    if (!rs.next()) {
                        System.out.println("Device not found.");
                        return;
                    }

                    String serial = rs.getString("serialno");
                    String type = rs.getString("devtype");
                    int active = rs.getInt("active");

                    System.out.println("\nDevice Details:");
                    System.out.println("Equipment Reference: " + deviceNo);
                    System.out.println("Serial Number: " + serial);
                    System.out.println("Device Type: " + type);

                    if (active == 0) {
                        System.out.println("This device is already inactive.");
                        return;
                    }

                    System.out.println("Status: Active");

                    System.out.print("\nAre you sure you want to deactivate this device? (Y/N): ");

                    String confirmation = scanner.nextLine().trim();

                    if (!confirmation.equalsIgnoreCase("Y")) {
                        System.out.println("Deactivation cancelled.");
                        return;
                    }

                    deactivateDevice(deviceNo);
                }

            } catch (SQLException e) {
                System.out.println("Error retrieving device: " + e.getMessage());
            }
        }

        private void deactivateDevice(String deviceNo) {

            String sql =
                    "UPDATE device SET active = 0, " +
                            "revno = revno + 1 " +
                            "WHERE devno = ? AND active = 1";

            try (PreparedStatement stmt = conn.prepareStatement(sql)) {

                stmt.setString(1, deviceNo);

                int rowsUpdated = stmt.executeUpdate();

                if (rowsUpdated > 0) {
                    System.out.println("\nDevice deactivated successfully.");
                } else {
                    System.out.println("Device could not be deactivated.");
                }

            } catch (SQLException e) {
                System.out.println("Error deactivating device: " + e.getMessage());
            }
        }
    }