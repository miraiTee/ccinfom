package records.VehClassGuide;

import java.sql.Connection;
import java.util.Scanner;

import records.VehClassGuide.crud.CreateVehClassGuide;
import records.VehClassGuide.crud.ReadVehClassGuide;
import records.VehClassGuide.crud.UpdateVehClassGuide;
import records.VehClassGuide.crud.DeleteVehClassGuide;

/**
 * Manages the CRUD operations for the vehicle classification guide.
 * Provides a menu for creating, viewing, searching, updating,
 * and deleting vehicle classifications.
 */
public class VehClassGuideRecord {

    private final Connection conn;
    private final Scanner scanner;

    /**
     * Initializes the vehicle classification records manager.
     *
     * @param conn database connection
     * @param scanner shared scanner for user input
     */
    public VehCountRecords(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    /**
     * Displays the vehicle classification management menu
     * and executes the selected operation.
     */
    public void run() {

        boolean running = true;

        while (running) {

            System.out.println("\n========== VEHICLE CLASSIFICATION GUIDE ==========");
            System.out.println("[1] Create Vehicle Classification");
            System.out.println("[2] View All Classifications");
            System.out.println("[3] Search Classification");
            System.out.println("[4] Update Classification");
            System.out.println("[5] Delete Classification");
            System.out.println("[6] Return to Records Menu");
            System.out.print("Enter choice: ");

            String input = scanner.nextLine().trim();

            int choice;

            try {
                choice = Integer.parseInt(input);
            } catch (NumberFormatException e) {
                System.out.println("Invalid choice. Enter a number.");
                continue;
            }

            switch (choice) {

                case 1:
                    // Create Vehicle Classification
                    CreateVehClassGuide create =
                            new CreateVehClassGuide(conn, scanner);
                    create.run();
                    break;

                case 2:
                    // View All Classifications
                    ReadVehClassGuide readAll =
                            new ReadVehClassGuide(conn, scanner);
                    readAll.viewAllClassifications();
                    break;

                case 3:
                    // Search Classification
                    ReadVehClassGuide search =
                            new ReadVehClassGuide(conn, scanner);
                    search.searchClassification();
                    break;

                case 4:
                    // Update Classification
                    UpdateVehClassGuide update =
                            new UpdateVehClassGuide(conn, scanner);
                    update.run();
                    break;

                case 5:
                    // Delete Classification
                    DeleteVehClassGuide delete =
                            new DeleteVehClassGuide(conn, scanner);
                    delete.run();
                    break;

                case 6:
                    running = false;
                    break;

                default:
                    System.out.println("Invalid choice.");
            }
        }
    }
}