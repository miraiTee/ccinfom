package records.VehClassGuide.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

/**
 * Handles the creation of vehicle classification entries
 * in the vehclassguide table.
 */
public class CreateVehClassGuide {

    private final Connection conn;
    private final Scanner scanner;

    /**
     * Initializes the vehicle classification creation handler.
     *
     * @param conn database connection
     * @param scanner shared scanner for user input
     */
    public CreateVehClassGuide(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    /**
     * Collects vehicle classification information
     * and saves it to the database.
     */
    public void run() {

        try {

            System.out.println("\n========== CREATE VEHICLE CLASSIFICATION ==========");

            // Get vehicle classification
            String vehicleClass = getVehicleClass();

            // Check if classification already exists
            if (classificationExists(vehicleClass)) {
                System.out.println("This vehicle classification already exists.");
                return;
            }

            // Get description
            System.out.print("Enter Description: ");
            String description = scanner.nextLine().trim();

            while (description.isEmpty() || description.length() > 45) {
                System.out.println("Description must be 1-45 characters.");
                System.out.print("Enter Description: ");
                description = scanner.nextLine().trim();
            }

            // Get required status
            int isRequired = getRequiredStatus();

            // Save classification
            saveClassification(vehicleClass, description, isRequired);

        } catch (SQLException e) {
            System.out.println("Error creating vehicle classification: "
                    + e.getMessage());
        }
    }

    /**
     * Gets a valid vehicle classification from the user.
     *
     * @return selected vehicle classification
     */
    private String getVehicleClass() {

        String[] classes = {
            "Car", "Motorcycle", "Bus",
            "Jeepney", "Truck", "Other"
        };

        while (true) {

            System.out.println("\nAvailable Vehicle Classifications:");

            for (int i = 0; i < classes.length; i++) {
                System.out.println("[" + (i + 1) + "] " + classes[i]);
            }

            System.out.print("Enter choice: ");
            String input = scanner.nextLine().trim();

            try {
                int choice = Integer.parseInt(input);

                if (choice >= 1 && choice <= classes.length) {
                    return classes[choice - 1];
                }

                System.out.println("Invalid selection.");

            } catch (NumberFormatException e) {
                System.out.println("Invalid input. Enter a number.");
            }
        }
    }

    /**
     * Checks whether a vehicle classification already exists.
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
     * Gets the required status from the user.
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
     * Inserts the vehicle classification into the database.
     *
     * @param vehicleClass classification name
     * @param description classification description
     * @param isRequired required status
     * @throws SQLException if the insertion fails
     */
    private void saveClassification(
            String vehicleClass,
            String description,
            int isRequired) throws SQLException {

        String sql = "INSERT INTO vehclassguide "
                + "(vehclass, description, required) "
                + "VALUES (?, ?, ?)";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, vehicleClass);
            stmt.setString(2, description);
            stmt.setInt(3, isRequired);

            stmt.executeUpdate();

            System.out.println("\nVehicle classification successfully created!");
            System.out.println("Classification: " + vehicleClass);
        }
    }
}