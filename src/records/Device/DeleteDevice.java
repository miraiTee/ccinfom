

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

            System.out.println("\n========== Delete/Deactivate Device ==========");
            System.out.print("Enter Equipment Reference: ");
            String deviceNo = scanner.nextLine().trim();

            String sql = "SELECT serialno, devtype, active, revno " +
                    "FROM device WHERE devno = ?";

            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, deviceNo);

                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("Device not found.");
                        return;
                    }

                    int active = rs.getInt("active");
                    long revno = rs.getLong("revno");
                    System.out.println("Serial Number: " + rs.getString("serialno"));
                    System.out.println("Device Type: " + rs.getString("devtype"));
                    System.out.println("Active: " + active);

                    String choice;
                    while (true) {
                        System.out.print("[1] Deactivate [2] Delete [3] Cancel: ");
                        choice = scanner.nextLine().trim();
                        if (choice.matches("[123]")) break;
                        System.out.println("Invalid choice.");
                    }
                    if (choice.equals("3")) return;

                    if (choice.equals("1") && active == 0) {
                        System.out.println("Device is already inactive.");
                        return;
                    }

                    if (choice.equals("2")) {
                        try (PreparedStatement check = conn.prepareStatement(
                                "SELECT devno FROM countperiod WHERE devno = ? " +
                                        "UNION ALL SELECT devno FROM radarcal WHERE devno = ?")) {
                            check.setString(1, deviceNo);
                            check.setString(2, deviceNo);
                            try (ResultSet used = check.executeQuery()) {
                                if (used.next()) {
                                    System.out.println("Cannot delete: device has dependent records.");
                                    return;
                                }
                            }
                        }
                    }

                    System.out.print("Are you sure? (Y/N): ");
                    if (!scanner.nextLine().trim().equalsIgnoreCase("Y")) return;

                    if (choice.equals("1")) {
                        deactivateDevice(deviceNo, revno);
                        return;
                    }

                    boolean originalAutoCommit = conn.getAutoCommit();
                    conn.setAutoCommit(false);

                    try {
                        for (String table : new String[]{"camera", "radar"}) {
                            try (PreparedStatement del = conn.prepareStatement(
                                    "DELETE FROM " + table + " WHERE devno = ?")) {
                                del.setString(1, deviceNo);
                                del.executeUpdate();
                            }
                        }

                        try (PreparedStatement del = conn.prepareStatement(
                                "DELETE FROM device WHERE devno = ? AND revno = ?")) {
                            del.setString(1, deviceNo);
                            del.setLong(2, revno);

                            if (del.executeUpdate() != 1) {
                                conn.rollback();
                                System.out.println("Record was changed. Try again.");
                                return;
                            }
                        }

                        conn.commit();
                        System.out.println("Device deleted.");

                    } catch (SQLException e) {
                        conn.rollback();
                        throw e;
                    } finally {
                        conn.setAutoCommit(originalAutoCommit);
                    }
                }
            } catch (SQLException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }

        private void deactivateDevice(String deviceNo, long revno) {

            String sql =
                    "UPDATE device SET active = 0, " +
                            "revno = revno + 1 " +
                            "WHERE devno = ? AND active = 1 AND revno = ?";

            try (PreparedStatement stmt = conn.prepareStatement(sql)) {

                stmt.setString(1, deviceNo);
                stmt.setLong(2, revno);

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
