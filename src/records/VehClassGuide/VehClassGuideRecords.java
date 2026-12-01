package records.VehClassGuide;

import app.Session;
import java.sql.Connection;
import java.util.Scanner;
import records.VehClassGuide.crud.CreateVehClassGuide;
import records.VehClassGuide.crud.DeleteVehClassGuide;
import records.VehClassGuide.crud.ReadVehClassGuide;
import records.VehClassGuide.crud.UpdateVehClassGuide;

/**
 * Menu for the shared vehicle classification guide (VEHCLASSGUIDE).
 * Everyone can view and search the guide; creating, updating and deleting
 * entries needs a supervisor account.
 */
public class VehClassGuideRecords {

    private final Connection conn;
    private final Scanner scanner;

    /**
     * @param conn database connection of the logged-in user
     * @param scanner shared scanner for user input
     */
    public VehClassGuideRecords(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    /** Shows the guide menu until the user goes back. */
    public void run() {
        boolean back = false;

        while (!back) {
            System.out.println("");
            System.out.println("Vehicle classification guide:");
            System.out.println("[ 1 ] : View all");
            System.out.println("[ 2 ] : Search");
            System.out.println("[ 3 ] : Create");
            System.out.println("[ 4 ] : Update");
            System.out.println("[ 5 ] : Delete");
            System.out.println("[ 0 ] : Back");
            System.out.print("Choice: ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1":
                    new ReadVehClassGuide(conn, scanner).viewAllClassifications();
                    break;
                case "2":
                    new ReadVehClassGuide(conn, scanner).searchClassification();
                    break;
                case "3":
                    if (Session.requireSupervisor("creating a classification")) {
                        new CreateVehClassGuide(conn, scanner).run();
                    }
                    break;
                case "4":
                    if (Session.requireSupervisor("updating a classification")) {
                        new UpdateVehClassGuide(conn, scanner).run();
                    }
                    break;
                case "5":
                    if (Session.requireSupervisor("deleting a classification")) {
                        new DeleteVehClassGuide(conn, scanner).run();
                    }
                    break;
                case "0":
                    back = true;
                    break;
                default:
                    System.out.println("Invalid choice");
            }
        }
    }
}