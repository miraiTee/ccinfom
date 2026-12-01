package records.Point;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Scanner;

/** Menu for Monitoring Point and Barangay management (Member 1). */
public class PointRecords {
    private final Connection conn;
    private final Scanner s;

    public PointRecords(Connection conn, Scanner s) {
        this.conn = conn;
        this.s = s;
    }

    public void run() {
        while (true) {
            System.out.println("\n========== MONITORING POINT MANAGEMENT ==========");
            System.out.println("[ 1 ] Search / Point Directory");
            System.out.println("[ 2 ] Create Point");
            System.out.println("[ 3 ] Edit Point Details");
            System.out.println("[ 4 ] Set Point Active (1) / Inactive (0)");
            System.out.println("[ 5 ] Delete Erroneous Point");
            System.out.println("[ 6 ] Barangay Register");
            System.out.println("[ 0 ] Return to Records Menu");

            int choice = PointInput.askInt(s, "Enter choice: ");
            try {
                switch (choice) {
                    case 1 -> new PointSearch(conn, s).run(false);
                    case 2 -> new CreatePoint(conn, s).run();
                    case 3 -> new UpdatePoint(conn, s).editDetails();
                    case 4 -> new UpdatePoint(conn, s).setActive();
                    case 5 -> new DeletePoint(conn, s).run();
                    case 6 -> new BarangayRecords(conn, s).run();
                    case 0 -> {
                        return;
                    }
                    default -> System.out.println("Invalid choice.");
                }
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
            }
        }
    }
}
