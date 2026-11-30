
package records.Device;

import java.sql.Connection;
import java.util.Scanner;


public class DeviceRecords {

        private final Connection conn;
        private final Scanner scanner;

        public DeviceRecords(Connection conn, Scanner scanner) {
            this.conn = conn;
            this.scanner = scanner;
        }

        public void run() {

            boolean running = true;

            while (running) {

                System.out.println("\n========== DEVICE MANAGEMENT ==========");
                System.out.println("[1] Create Device");
                System.out.println("[2] View All Devices");
                System.out.println("[3] Search Device");
                System.out.println("[4] Update Device");
                System.out.println("[5] Delete/Deactivate Device");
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
                        // Create Device
                        CreateDevice create = new CreateDevice(conn, scanner);
                        create.run();
                        break;

                    case 2:
                        // View All Devices
                        ReadDevice readAll = new ReadDevice(conn, scanner);
                        readAll.viewAllDevices();
                        break;

                    case 3:
                        // Search Device
                        ReadDevice search = new ReadDevice(conn, scanner);
                        search.searchDevice();
                        break;

                    case 4:
                        // Update Device
                        UpdateDevice update = new UpdateDevice(conn, scanner);
                        update.run();
                        break;
                    case 5:
                        // Delete/Deactivate Device
                        DeleteDevice delete = new DeleteDevice(conn, scanner);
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
