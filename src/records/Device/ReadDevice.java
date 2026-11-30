

package records.Device;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;


    public class ReadDevice {

        private final Connection conn;
        private final Scanner scanner;

        public ReadDevice(Connection conn, Scanner scanner){
            this.conn = conn;
            this.scanner = scanner;
        }

        public void viewAllDevices(){

            String sql = "SELECT d.devno, d.serialno, m.mfrname, " +
                         "d.devtype, d.active, " +
                         "c.resmp, c.nightmod, " +
                         "r.freqghz, r.rangem " +
                         "FROM DEVICE d " +
                         "JOIN MANUFACTURER m " +
                               "ON d.mfrcode = m.mfrcode " +
                         "LEFT JOIN CAMERA c " +
                               "ON d.devno = c.devno " +
                         "LEFT JOIN RADAR r " +
                                "ON d.devno = r.devno " +
                         "ORDER BY d.devno ASC";

            displayDevices(sql, null);
        }


        public void searchDevice(){
            System.out.println("\n============ Search Device ============");
            System.out.println("Enter Equipment Reference: ");

            String deviceNo = scanner.nextLine().trim();

            if(deviceNo.isEmpty()){
                System.out.println("Equipment Reference cannot be empty");
                return;
            }

            String sql = "SELECT d.devno, d.serialno, m.mfrname, " +
                         "d.devtype, d.active, " +
                         "c.resmp, c.nightmod, " +
                         "r.freqghz, r.rangem " +
                         "FROM DEVICE d " +
                         "JOIN MANUFACTURER m " +
                               "ON d.mfrcode = m.mfrcode " +
                         "LEFT JOIN CAMERA c " +
                                "ON d.devno = c.devno " +
                         "LEFT JOIN RADAR r " +
                               "ON d.devno = r.devno " +
                         "WHERE d.devno = ?";

            displayDevices(sql, deviceNo);
        }

        private void displayDevices(String sql, String deviceNo){

            try(PreparedStatement stmt = conn.prepareStatement(sql)){
                if(deviceNo != null){
                    stmt.setString(1, deviceNo);
                }

                try(ResultSet rs = stmt.executeQuery()){
                    System.out.println("\n============ Device Records ============");

                    boolean found = false;

                    while (rs.next()){
                        found = true;
                        String type = rs.getString("devtype");

                        System.out.println("------------------------------------");
                        System.out.println("Equipment Reference: " + rs.getString("devno"));
                        System.out.println("Serial Number: " + rs.getString("serialno"));
                        System.out.println("Device Type: " + type);

                        if(rs.getInt("active") == 1){
                            System.out.println("Status: Active");
                        }
                        else {
                            System.out.println("Status: Inactive");
                        }

                        if(type.equals("Camera")){
                            System.out.println("Resolution: " + rs.getDouble("resmp") + " MP");
                            System.out.println("Night Mode: " + rs.getString("nightmod"));
                        }
                        else if(type.equals("Radar")){
                            System.out.println("Frequency: " + rs.getDouble("freqghz") + " GHz");
                            System.out.println("Detection Range: " + rs.getDouble("rangem") + " meters");
                        }
                    }

                    if(!found){
                        System.out.println("No device records found");
                    }

                    System.out.println("------------------------------------");
                }

            } catch (SQLException e){
                System.out.println("Error Retrieving device records: " + e.getMessage());
            }
        }




    }
