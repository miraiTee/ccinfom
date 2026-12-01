package records.VehClassGuide.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

/**
 * Handles viewing and searching vehicle classification entries
 * from the VEHCLASSGUIDE table.
 */
public class ReadVehClassGuide {

    private final Connection conn;
    private final Scanner scanner;

    /**
     * Initializes the vehicle classification reader.
     *
     * @param conn database connection
     * @param scanner shared scanner for user input
     */
    public ReadVehClassGuide(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    /**
     * Displays all vehicle classifications in the database.
     */
    public void viewAllClassifications() {

        String sql = "SELECT vehclass, description, isrequired "
                + "FROM VEHCLASSGUIDE ORDER BY vehclass";

        try (PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            System.out.println("\n========== VEHICLE CLASSIFICATIONS ==========");

            System.out.printf("%-15s %-10s %s%n",
                    "CLASSIFICATION", "REQUIRED", "DESCRIPTION");

            System.out.println(
                    "--------------------------------------------------------------------------");

            boolean found = false;

            while (rs.next()) {

                found = true;

                System.out.printf("%-15s %-10s %s%n",
                        rs.getString("vehclass"),
                        rs.getInt("isrequired") == 1 ? "Yes" : "No",
                        rs.getString("description"));
            }

            if (!found) {
                System.out.println("No vehicle classifications found.");
            }

        } catch (SQLException e) {
            System.out.println("Error viewing classifications: "
                    + e.getMessage());
        }
    }

    /**
     * Searches for a specific vehicle classification.
     */
    public void searchClassification() {

        System.out.println("\n========== SEARCH VEHICLE CLASSIFICATION ==========");
        System.out.print("Enter Vehicle Classification: ");

        String vehicleClass = scanner.nextLine().trim();

        if (vehicleClass.isEmpty()) {
            System.out.println("Classification cannot be empty.");
            return;
        }

        String sql = "SELECT vehclass, description, isrequired "
                + "FROM VEHCLASSGUIDE WHERE vehclass = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, vehicleClass);

            try (ResultSet rs = stmt.executeQuery()) {

                if (rs.next()) {

                    System.out.println("\nClassification Found:");
                    System.out.println("Vehicle Class: "
                            + rs.getString("vehclass"));
                    System.out.println("Description: "
                            + rs.getString("description"));
                    System.out.println("Required: "
                            + (rs.getInt("isrequired") == 1 ? "Yes" : "No"));

                } else {
                    System.out.println("No matching classification found.");
                }
            }

        } catch (SQLException e) {
            System.out.println("Error searching classification: "
                    + e.getMessage());
        }
    }
}