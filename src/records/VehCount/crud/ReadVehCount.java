package records.VehCount.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;
import records.CountPeriod.PeriodLock;
import records.CountPeriod.PeriodLock.Rejected;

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
                SELECT
                    vc.periodno,
                    vc.vehclass,
                    vc.vehicles,
                    vc.notes,
                    vc.revno,
                    cp.status,
                    cp.pointno,
                    p.pointnam,
                    p.coverage,
                    cp.directn,
                    cp.startat,
                    cp.endat,
                    cp.method,
                    cp.devno,
                    d.serialno
                FROM vehcount vc
                JOIN countperiod cp
                    ON cp.periodno = vc.periodno
                JOIN point p
                    ON cp.pointno = p.pointno
                LEFT JOIN device d
                    ON cp.devno = d.devno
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
                        SELECT
                            vc.periodno,
                            vc.vehclass,
                            vc.vehicles,
                            vc.notes,
                            vc.revno,
                            cp.status,
                            cp.pointno,
                            p.pointnam,
                            p.coverage,
                            cp.directn,
                            cp.startat,
                            cp.endat,
                            cp.method,
                            cp.devno,
                            d.serialno
                        FROM vehcount vc
                        JOIN countperiod cp
                            ON cp.periodno = vc.periodno
                        JOIN point p
                            ON cp.pointno = p.pointno
                        LEFT JOIN device d
                            ON cp.devno = d.devno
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
                        SELECT
                            vc.periodno,
                            vc.vehclass,
                            vc.vehicles,
                            vc.notes,
                            vc.revno,
                            cp.status,
                            cp.pointno,
                            p.pointnam,
                            p.coverage,
                            cp.directn,
                            cp.startat,
                            cp.endat,
                            cp.method,
                            cp.devno,
                            d.serialno
                        FROM vehcount vc
                        JOIN countperiod cp
                            ON cp.periodno = vc.periodno
                        JOIN point p
                            ON cp.pointno = p.pointno
                        LEFT JOIN device d
                            ON cp.devno = d.devno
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
                        SELECT
                            vc.periodno,
                            vc.vehclass,
                            vc.vehicles,
                            vc.notes,
                            vc.revno,
                            cp.status,
                            cp.pointno,
                            p.pointnam,
                            p.coverage,
                            cp.directn,
                            cp.startat,
                            cp.endat,
                            cp.method,
                            cp.devno,
                            d.serialno
                        FROM vehcount vc
                        JOIN countperiod cp
                            ON cp.periodno = vc.periodno
                        JOIN point p
                            ON cp.pointno = p.pointno
                        LEFT JOIN device d
                            ON cp.devno = d.devno
                        WHERE vc.periodno = ?
                            AND vc.vehclass = ?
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

        while (rs.next()) {
            found = true;

            String notes = rs.getString("notes");

            if (notes == null || notes.isEmpty()) {
                notes = "-";
            }

            System.out.println("\n----------------------------------------");
            System.out.println("Period Number: "
                    + rs.getString("periodno"));

            System.out.println("Point Number: "
                    + rs.getString("pointno"));

            System.out.println("Point Name: "
                    + rs.getString("pointnam"));

            System.out.println("Coverage: "
                    + rs.getString("coverage"));

            System.out.println("Direction: "
                    + rs.getString("directn"));

            System.out.println("Start: "
                    + rs.getTimestamp("startat"));

            System.out.println("End: "
                    + rs.getTimestamp("endat"));

            System.out.println("Method: "
                    + rs.getString("method"));

            String deviceNo = rs.getString("devno");

            if (deviceNo != null) {
                System.out.println("Device: "
                        + deviceNo + " - "
                        + rs.getString("serialno"));
            } else {
                System.out.println("Device: None");
            }

            System.out.println("Status: "
                    + rs.getString("status"));

            System.out.println("\nVehicle Classification: "
                    + rs.getString("vehclass"));

            System.out.println("Vehicle Count: "
                    + rs.getLong("vehicles"));

            System.out.println("Revision Number: "
                    + rs.getLong("revno"));

            System.out.println("Notes: " + notes);
            System.out.println("----------------------------------------");
        }

        if (!found) {
            System.out.println("No vehicle-count records found.");
        }
    }
}
