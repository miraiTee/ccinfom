// mago
package records.CountPeriod;

import app.Session;
import java.sql.Connection;
import java.util.Scanner;
import records.CountPeriod.crud.*;

/***
 * Count period records.
 * CountPeriod
 */
public class CountPeriodRecords {

    private Connection conn;
    private Scanner s;

    private CreatePeriods create;
    private ReadPeriods read;
    private UpdatePeriods update;
    private DeletePeriods delete;

    public CountPeriodRecords(Connection conn, Scanner s){
        this.conn = conn;
        this.s = s;
        create = new CreatePeriods(conn, s);
        read = new ReadPeriods(conn, s);
        update = new UpdatePeriods(conn, s);
        delete = new DeletePeriods(conn, s);
    }

    public void run(){

        int choice = -1;
        while (choice != 0){
            displayMenu();
            choice = readInt();

            switch(choice){
                case 1 -> create.run();
                case 2 -> read.run();
                case 3 -> update.run();
                case 4 -> {
                    // Deleting is supervisor-only; operators never see this option
                    if (Session.requireSupervisor("delete a period")) {
                        delete.run();
                    }
                }
                case 0 -> System.out.println("Returning to main menu.");
                default -> System.out.println("Invalid choice");
            }
        }
    }

    public void displayMenu(){
        System.out.println("");
        System.out.println("Count Period Records");
        System.out.println("[ 1 ] Create New Periods.");
        System.out.println("[ 2 ] Search for Periods.");
        System.out.println("[ 3 ] Edit Periods.");
        if (Session.isSupervisor()) {
            System.out.println("[ 4 ] Delete Periods.");
        }
        System.out.println("[ 0 ] Return to main.");
    }

    /** Reads a menu number. Returns -1 for anything that isn't a number. */
    private int readInt() {
        System.out.print("Choice: ");
        try {
            return Integer.parseInt(s.nextLine().trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}