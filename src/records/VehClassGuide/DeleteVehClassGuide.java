package records.VehClassGuide.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

public class DeleteVehClassGuide {

    private final Connection conn;
    private final Scanner scanner;

    public DeleteVehClassGuide(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    public void run() {
        System.out.print("Enter vehicle classification: ");
        String vehClass = scanner.nextLine().trim();

        if (vehClass.isEmpty()) {
            System.out.println("Classification cannot be empty.");
            return;
        }

        int requiredStatus = getRequiredStatus(vehClass);

        if (requiredStatus == -1) {
            System.out.println("Classification not found.");
            return;
        }

        if (requiredStatus == 1) {
            System.out.println("Cannot delete this classification.");
            System.out.println("It is currently marked as required.");
            return;
        }

        if (isReferenced(vehClass)) {
            System.out.println("Cannot delete this classification.");
            System.out.println("It is referenced by existing vehicle count records.");
            return;
        }

        System.out.print("Are you sure you want to delete "
                + vehClass + "? (Y/N): ");

        String confirmation = scanner.nextLine().trim();

        if (!confirmation.equalsIgnoreCase("Y")) {
            System.out.println("Deletion cancelled.");
            return;
        }

        deleteClassification(vehClass);
    }

    private int getRequiredStatus(String vehClass) {
        String sql = "SELECT isrequired FROM VEHCLASSGUIDE WHERE vehclass = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, vehClass);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("isrequired");
                }
            }

        } catch (SQLException e) {
            System.out.println("Error checking classification: " + e.getMessage());
        }

        return -1;
    }

    private boolean isReferenced(String vehClass) {
        String sql = "SELECT COUNT(*) FROM VEHCOUNT WHERE vehclass = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, vehClass);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1) > 0;
                }
            }
        } catch (SQLException e) {
            System.out.println("Error checking vehicle count records: "
                    + e.getMessage());
            return true;
        }

        return true;
    }

    private void deleteClassification(String vehClass) {
        String sql = "DELETE FROM VEHCLASSGUIDE WHERE vehclass = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, vehClass);

            int rowsAffected = ps.executeUpdate();

            if (rowsAffected > 0) {
                System.out.println("Classification deleted successfully.");
            } else {
                System.out.println("Classification could not be deleted.");
            }

        } catch (SQLException e) {
            System.out.println("Error deleting classification: " + e.getMessage());
        }
    }
}
