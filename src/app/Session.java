// mago
package app;



import java.sql.Connection;
import java.sql.SQLException;
import java.util.Scanner;

/***
 * Singleton class used to define a user's session in the app.
 * If the user's profile is changed, soo too does the session's instance is.
 * 
 * Contains a profile and valid connection with it.
 * 
 * Session
 */
public class Session {
    private static Session instance;
    private Profile userProfile;
    private Connection connection;

    private static boolean operator = false;
    private static boolean supervisor = false;

    private Session(Profile profile, Connection conn) {
        this.userProfile = profile;
        this.connection = conn;
    }

    public static Session startSession(Profile profile, Connection conn) {
        instance = new Session(profile, conn);
        return instance;
    }

    public static Session getInstance() {
        return instance;
    }

    public void invalidate() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                System.out.println("Database connection closed.");
            }
        } catch (SQLException e) {
            System.err.println("Error closing connection: " + e.getMessage());
        }
        instance = null;
    }

    public Connection getConnection() {
        return connection;
    }

    public Profile getUserProfile() {
        return userProfile;
    }
    
    public static boolean isAuthenticated() {
        return instance != null;
    }

    public static void login(Scanner s) {
        System.out.print("Role (1 = Operator, 2 = Supervisor): ");
        if (!s.nextLine().trim().equals("2")) {
            supervisor = false;
            System.out.println("Continuing as Operator.");
            return;
        }

        String pin = System.getenv("EDSA_SUPERVISOR_PIN");
        System.out.print("Supervisor PIN: ");
        String entered = s.nextLine().trim();

        supervisor = pin != null && !pin.isEmpty() && pin.equals(entered);
        System.out.println(supervisor
                ? "Continuing as Supervisor."
                : "Wrong PIN, or no PIN is configured. Continuing as Operator.");
    }

    public static boolean isSupervisor() { return supervisor; }
}