package records.VehCount.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

public class ReadVehCount {
    private final Connection conn;
    private final Scanner scanner;


    public ReadVehCount(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    public void viewAllRecords() {
        System.out.println("\n========== ALL VEHICLE-COUNT RECORDS ==========");

        String sql = """
                SELECT vc.periodno, vc.vehclass, vc.vehicles,
                       vc.notes, vc.revno, cp.status
                FROM vehcount vc
                JOIN countperiod cp ON cp.periodno = vc.periodno
                ORDER BY vc.periodno, vc.vehclass
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            displayRecords(rs);

        } catch (SQLException e) {
            System.out.println("Error retrieving vehicle-count records: "
                    + e.getMessage());
        }
    }

    public void searchRecords() {
        System.out.println("\n========== SEARCH VEHICLE-COUNT RECORDS ==========");
        System.out.println("[1] Search by Period Number");
        System.out.println("[2] Search by Vehicle Classification");
        System.out.println("[3] Search by Period and Classification");
        System.out.print("Enter choice: ");

        String choice = scanner.nextLine().trim();

        String sql;
        String periodNo = null;
        String vehClass = null;

        switch (choice) {
            case "1":
                System.out.print("Enter period number: ");
                periodNo = scanner.nextLine().trim();

                sql = """
                        SELECT vc.periodno, vc.vehclass, vc.vehicles,
                               vc.notes, vc.revno, cp.status
                        FROM vehcount vc
                        JOIN countperiod cp ON cp.periodno = vc.periodno
                        WHERE vc.periodno = ?
                        ORDER BY vc.vehclass
                        """;
                break;

            case "2":
                vehClass = selectVehicleClass();

                if (vehClass == null) {
                    return;
                }

                sql = """
                        SELECT vc.periodno, vc.vehclass, vc.vehicles,
                               vc.notes, vc.revno, cp.status
                        FROM vehcount vc
                        JOIN countperiod cp ON cp.periodno = vc.periodno
                        WHERE vc.vehclass = ?
                        ORDER BY vc.periodno
                        """;
                break;

            case "3":
                System.out.print("Enter period number: ");
                periodNo = scanner.nextLine().trim();

                vehClass = selectVehicleClass();

                if (vehClass == null) {
                    return;
                }

                sql = """
                        SELECT vc.periodno, vc.vehclass, vc.vehicles,
                               vc.notes, vc.revno, cp.status
                        FROM vehcount vc
                        JOIN countperiod cp ON cp.periodno = vc.periodno
                        WHERE vc.periodno = ? AND vc.vehclass = ?
                        """;
                break;

            default:
                System.out.println("Invalid choice.");
                return;
        }

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            if (choice.equals("1")) {
                ps.setString(1, periodNo);
            } else if (choice.equals("2")) {
                ps.setString(1, vehClass);
            } else {
                ps.setString(1, periodNo);
                ps.setString(2, vehClass);
            }

            try (ResultSet rs = ps.executeQuery()) {
                displayRecords(rs);
            }

        } catch (SQLException e) {
            System.out.println("Error searching vehicle-count records: "
                    + e.getMessage());
        }
    }

    private String selectVehicleClass() {
        String[] classes = {
            "Car", "Motorcycle", "Bus", "Jeepney", "Truck", "Other"
        };

        System.out.println("\nVehicle Classifications:");

        for (int i = 0; i < classes.length; i++) {
            System.out.println("[" + (i + 1) + "] " + classes[i]);
        }

        System.out.print("Select classification: ");
        String input = scanner.nextLine().trim();

        try {
            int choice = Integer.parseInt(input);

            if (choice >= 1 && choice <= classes.length) {
                return classes[choice - 1];
            }

        } catch (NumberFormatException e) {
            System.out.println("Invalid input.");
            return null;
        }

        System.out.println("Invalid classification.");
        return null;
    }

    private void displayRecords(ResultSet rs) throws SQLException {
        boolean found = false;

        System.out.printf("%-18s %-14s %-12s %-12s %-8s %-12s%n",
                "Period No.", "Class", "Vehicles", "Revision", "Status", "Notes");

        System.out.println("----------------------------------------------------------------------------");

        while (rs.next()) {
            found = true;

            String notes = rs.getString("notes");

            if (notes == null || notes.isEmpty()) {
                notes = "-";
            }

            System.out.printf("%-18s %-14s %-12d %-12d %-8s %-12s%n",
                    rs.getString("periodno"),
                    rs.getString("vehclass"),
                    rs.getLong("vehicles"),
                    rs.getLong("revno"),
                    rs.getString("status"),
                    notes);
        }

        if (!found) {
            System.out.println("No vehicle-count records found.");
        }
    }
}