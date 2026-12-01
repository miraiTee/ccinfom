package records.RadarCal;

import java.sql.Connection;
import java.util.Scanner;

import records.RadarCal.crud.CreateRadarCal;
import records.RadarCal.crud.DeleteRadarCal;
import records.RadarCal.crud.ReadRadarCal;
import records.RadarCal.crud.UpdateRadarCal;


public class RadarCalRecords {
    private final Connection conn;

    private final Scanner scanner;


    public RadarCalRecords(Connection conn, Scanner scanner) {
        this.conn = conn;
        this.scanner = scanner;
    }

    public void run() {
        boolean running = true;

        while (running) {
            System.out.println("\n=== RADAR CALIBRATION RECORDS ===");
            System.out.println("[1] Create Radar Calibration");
            System.out.println("[2] View All Records");
            System.out.println("[3] Search Record");
            System.out.println("[4] Update Record");
            System.out.println("[5] Delete Record");
            System.out.println("[6] Return to Records Menu");
            System.out.print("Enter choice: ");

            String input = scanner.nextLine().trim();

            int choice;

            try {
                choice = Integer.parseInt(input);
            } catch (NumberFormatException e) {
                System.out.println("Invalid input. Please enter a number.");
                continue;
            }

            switch (choice) {
                case 1:
                    new CreateRadarCal(conn, scanner).run();
                    break;

                case 2:
                    new ReadRadarCal(conn, scanner).viewAllRecords();
                    break;

                case 3:
                    new ReadRadarCal(conn, scanner).searchRecords();
                    break;

                case 4:
                    new UpdateRadarCal(conn, scanner).run();
                    break;

                case 5:
                    new DeleteRadarCal(conn, scanner).run();
                    break;

                case 6:
                    running = false;
                    break;

                default:
                    System.out.println("Invalid choice. Please try again.");
            }
        }
    }
}
