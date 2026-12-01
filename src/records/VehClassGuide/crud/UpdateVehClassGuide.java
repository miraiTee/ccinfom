package records.VehClassGuide.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

/**
 * Handles updating vehicle classification entries
 * in the vehclassguide table.
 */
public class UpdateVehClassGuide {

    private final Connection conn;
    private final Scanner scanner;

    /**
     * Initializes the vehicle classification update handler.
     *
     * @param conn database connection
     * @param scanner shared scanner for user input
     */
    public UpdateVehClassGuide(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    /**
     * Collects the classification to update and its new information.
     */
    public void run() {

        try {

            System.out.println("\n========== UPDATE VEHICLE CLASSIFICATION ==========");

            System.out.print("Enter Vehicle Classification: ");
            String vehicleClass = scanner.nextLine().trim();

            if (vehicleClass.isEmpty()) {
                System.out.println("Classification cannot be empty.");
                return;
            }

            // Check if classification exists
            if (!classificationExists(vehicleClass)) {
                System.out.println("Vehicle classification not found.");
                return;
            }

            System.out.println("\n[1] Update Description");
            System.out.println("[2] Update Required Status");
            System.out.println("[3] Update Both");
            System.out.print("Enter choice: ");

            String input = scanner.nextLine().trim();

            int choice;

            try {
                choice = Integer.parseInt(input);
            } catch (NumberFormatException e) {
                System.out.println("Invalid choice.");
                return;
            }

            if (choice < 1 || choice > 3) {
                System.out.println("Invalid choice.");
                return;
            }

            String description = null;
            Integer isRequired = null;

            // Update description
            if (choice == 1 || choice == 3) {

                System.out.print("Enter New Description: ");
                description = scanner.nextLine().trim();

                while (description.isEmpty() || description.length() > 45) {
                    System.out.println("Description must be 1-45 characters.");
                    System.out.print("Enter New Description: ");
                    description = scanner.nextLine().trim();
                }
            }

            // Update required status
            if (choice == 2 || choice == 3) {
                isRequired = getRequiredStatus();
            }

            updateClassification(vehicleClass, description, isRequired);

        } catch (SQLException e) {
            System.out.println("Error updating vehicle classification: "
                    + e.getMessage());
        }
    }

    /**
     * Checks whether the specified classification exists.
     *
     * @param vehicleClass classification to check
     * @return true if the classification exists
     * @throws SQLException if a database error occurs
     */
    private boolean classificationExists(String vehicleClass)
            throws SQLException {

        String sql = "SELECT vehclass FROM vehclassguide WHERE vehclass = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, vehicleClass);

            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Gets the new required status from the user.
     *
     * @return 1 if required, 0 otherwise
     */
    private int getRequiredStatus() {

        while (true) {

            System.out.println("\nIs this classification required?");
            System.out.println("[1] Yes");
            System.out.println("[0] No");
            System.out.print("Enter choice: ");

            String input = scanner.nextLine().trim();

            if (input.equals("1")) {
                return 1;
            }

            if (input.equals("0")) {
                return 0;
            }

            System.out.println("Invalid choice. Enter 1 or 0.");
        }
    }

    /**
     * Updates the selected classification in the database.
     *
     * @param vehicleClass classification to update
     * @param description new description, or null if unchanged
     * @param isRequired new required status, or null if unchanged
     * @throws SQLException if the update fails
     */
    private void updateClassification(
            String vehicleClass,
            String description,
            Integer isRequired) throws SQLException {

        StringBuilder sql = new StringBuilder(
                "UPDATE vehclassguide SET ");

        if (description != null) {
            sql.append("description = ?");
        }

        if (isRequired != null) {
            if (description != null) {
                sql.append(", ");
            }
            sql.append("required = ?");
        }

        sql.append(" WHERE vehclass = ?");

        try (PreparedStatement stmt = conn.prepareStatement(sql.toString())) {

            int parameter = 1;

            if (description != null) {
                stmt.setString(parameter++, description);
            }

            if (isRequired != null) {
                stmt.setInt(parameter++, isRequired);
            }

            stmt.setString(parameter, vehicleClass);

            int rows = stmt.executeUpdate();

            if (rows > 0) {
                System.out.println("\nVehicle classification successfully updated!");
            } else {
                System.out.println("No changes were made.");
            }
        }
    }
}