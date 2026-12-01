package app;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/***
 * Singleton class used to define a user's session in the app.
 * If the user's profile is changed, soo too does the session's instance is.
 * 
 * Contains a profile and valid connection with it.
 * 
 * The role (Operator, Supervisor or Admin) comes from the user's MySQL account
 * (see GROUP10_Roles_Script.sql). It is read once when the session starts,
 * so it never carries over to the next user after a profile change.
 * 
 * Session
 */
public class Session {
    private static Session instance;
    private Profile userProfile;
    private Connection connection;
    private String role; // "admin", "supervisor" or "operator"

    private Session(Profile profile, Connection conn) {
        this.userProfile = profile;
        this.connection = conn;
        this.role = detectRole(conn);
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

    public static boolean isSupervisor() {
        return instance != null && "supervisor".equals(instance.role);
    }

    public static boolean isAdmin() {
        return instance != null && "admin".equals(instance.role);
    }

    /** Label for display, e.g. in the main menu. */
    public static String roleLabel() {
        if (isAdmin()) return "Admin";
        if (isSupervisor()) return "Supervisor";
        return "Operator";
    }

    public static boolean requireSupervisor(String action) {
        if (isSupervisor()) return true;
        System.out.println("Not authorized: " + action + " needs a supervisor account.");
        return false;
    }

    /**
     * Reads the active MySQL role. CURRENT_ROLE() returns text such as
     * `edsa_admin`@`%`, so the app roles are matched by their full edsa_ names.
     * Any failure falls back to the least-privileged role.
     */
    private static String detectRole(Connection conn) {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT CURRENT_ROLE()")) {
            if (!rs.next()) return "operator";
            String roles = rs.getString(1);
            if (roles == null) return "operator";
            if (roles.contains("edsa_admin")) return "admin";
            if (roles.contains("edsa_supervisor")) return "supervisor";
            return "operator";
        } catch (SQLException e) {
            return "operator"; // least privilege on any failure
        }
    }
}