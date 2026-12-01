package records.VehCount;

import java.sql.Connection;
import java.util.Scanner;
import records.VehClassGuide.crud.CreateVehClassGuide;
import records.VehClassGuide.crud.DeleteVehClassGuide;
import records.VehClassGuide.crud.ReadVehClassGuide;
import records.VehClassGuide.crud.UpdateVehClassGuide;

/**
 * Manages CRUD operations for vehicle-count records.
 * Provides a menu for creating, viewing, searching,
 * updating, and deleting vehicle counts.
 */
public class VehCountRecords {

    private final Connection conn;
    private final Scanner scanner;

    /**
     * Initializes the vehicle-count records manager.
     *
     * @param conn database connection
     * @param scanner shared scanner for user input
     */
    public VehCountRecords(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    /**
     * Displays the vehicle-count management menu
     * and executes the selected operation.
     */
    public void run() {

        boolean running = true;

        while (running) {

            System.out.println("\n========== VEHICLE COUNT MANAGEMENT ==========");
            System.out.println("[1] Create Vehicle Count");
            System.out.println("[2] View All Vehicle Counts");
            System.out.println("[3] Search Vehicle Counts");
            System.out.println("[4] Update Vehicle Count");
            System.out.println("[5] Delete Vehicle Count");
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
                    CreateVehCount create =
                            new CreateVehCount(conn, scanner);
                    create.run();
                    break;

                case 2:
                    ReadVehCount readAll =
                            new ReadVehCount(conn, scanner);
                    readAll.viewAllRecords();
                    break;

                case 3:
                    ReadVehCount search =
                            new ReadVehCount(conn, scanner);
                    search.searchRecords();
                    break;

                case 4:
                    UpdateVehCount update =
                            new UpdateVehCount(conn, scanner);
                    update.run();
                    break;

                case 5:
                    DeleteVehCount delete =
                            new DeleteVehCount(conn, scanner);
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
