import app.Database;
import app.Profile;
import app.Session;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;
import records.CountPeriod.CountPeriodRecords;
import records.Device.DeviceRecords;
import records.Point.PointRecords;
import records.RadarCal.RadarCalRecords;
import records.VehClassGuide.VehClassGuideRecords;
import records.VehCount.VehCountRecords;
import reports.CompletedPoint.CICReport;
import reports.DeviceReport.DeviceReport;
import reports.PointCounts.PointCountsReport;
import reports.VehCountReport.VehCountReport;

public class App {

    public static Scanner s = new Scanner(System.in);

    private static final int SETUP_OK = 0;
    private static final int SETUP_CANCELLED = 1;
    private static final int SETUP_FAILED = 2;

    private static final String USERNAME_PATTERN = "[a-z][a-z0-9_]{2,15}";

    public static void main(String[] args) {
        System.out.println("EDSA Traffic Monitoring.");
        if (!startupCheck()) {
            System.out.println("Goodbye.");
            return;
        }
        boolean running = true;

        while (running) {
            if (!Session.isAuthenticated()) {
                if (!handleLogin()) {
                    running = false;
                }
            } else {
                int choice = mainMenu();
                switch (choice) {
                    case 1:
                        if (Session.isAdmin()) {
                            handleStaffMenu();
                        } else {
                            handleRecords();
                        }
                        break;
                    case 2:
                        if (Session.isAdmin()) {
                            System.out.println("Invalid choice");
                        } else {
                            handleReports();
                        }
                        break;
                    case 3:
                        changeOwnPassword();
                        break;
                    case 4:
                        // invalidate() closes the connection itself
                        Session.getInstance().invalidate();
                        break;
                    case 5:
                        Session.getInstance().invalidate();
                        running = false;
                        break;
                    default:
                        System.out.println("Invalid choice");
                }
            }
        }
        System.out.println("Goodbye.");
    }

    private static int readInt() {
        System.out.print("Choice: ");
        String line = s.nextLine().trim();
        try {
            return Integer.parseInt(line);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String readSecret(String prompt) {
        java.io.Console console = System.console();
        if (console != null) {
            char[] pw = console.readPassword(prompt);
            return pw == null ? "" : new String(pw);
        }
        System.out.print(prompt);
        return s.nextLine();
    }

    /**
     * Asks whether the database exists and runs setup if not.
     * Returns true to continue to login, false to exit the app.
     * Loops instead of recursing when setup is cancelled.
     */
    private static boolean startupCheck() {
        while (true) {
            System.out.println("");
            if (askYesNo("Is the database already set up on this machine?")) {
                return true;
            }
            int result = runSetup();
            if (result != SETUP_CANCELLED) {
                return result == SETUP_OK;
            }
        }
    }

    /**
     * Runs setup until it succeeds, is cancelled, or the user gives up.
     * SETUP_OK        -> continue to login (setup done, or user chose to continue anyway)
     * SETUP_CANCELLED -> user backed out at the username prompt
     * SETUP_FAILED    -> user chose to exit
     */
    private static int runSetup() {
        while (true) {
            int result = handleSetup();
            if (result == SETUP_OK || result == SETUP_CANCELLED) {
                return result;
            }

            String c;
            do {
                System.out.println("");
                System.out.println("Setup did not finish.");
                System.out.println("[ 1 ] : Try setup again");
                System.out.println("[ 2 ] : Continue to login anyway");
                System.out.println("[ 3 ] : Exit");
                System.out.print("Choice: ");
                c = s.nextLine().trim();
                if (!c.equals("1") && !c.equals("2") && !c.equals("3")) {
                    System.out.println("Invalid choice");
                }
            } while (!c.equals("1") && !c.equals("2") && !c.equals("3"));

            if (c.equals("2")) return SETUP_OK;
            if (c.equals("3")) return SETUP_FAILED;
        }
    }

    private static boolean askYesNo(String question) {
        while (true) {
            System.out.print(question + " (y/n): ");
            String a = s.nextLine().trim().toLowerCase();
            if (a.equals("y") || a.equals("yes")) return true;
            if (a.equals("n") || a.equals("no")) return false;
            System.out.println("Please answer y or n.");
        }
    }

    private static int handleSetup() {
        System.out.println("");
        System.out.println("Database setup. Enter your existing MySQL admin account (usually root).");
        System.out.print("MySQL username (Enter to cancel): ");
        String admin = s.nextLine().trim();
        if (admin.isEmpty()) {
            System.out.println("Setup cancelled.");
            return SETUP_CANCELLED;
        }

        String password = readSecret("Password for " + admin + ": ");

        try {
            new Database().ensureExists(admin, password, App::promptStaffPasswords);
            System.out.println("Database is ready. Log in with one of the staff accounts.");
            return SETUP_OK;
        } catch (SQLException | java.io.IOException e) {
            System.out.println("Setup failed: " + e.getMessage());
            return SETUP_FAILED;
        }
    }

    /**
     * Supplies the placeholder-to-password map that Database.ensureExists fills into the
     * roles script (e.g. "__ADMIN_PW__" -> password). Currently it only prints a notice and
     * returns an empty map, so this works only if the roles script already contains real
     * passwords. If the script still has __XXX_PW__ placeholders, setup will fail with
     * "has a placeholder with no password" until this method prompts for them.
     */
    private static Map<String, String> promptStaffPasswords() {
        System.out.println("");
        System.out.println("Staff accounts (edsa_operator1, edsa_supervisor1, edsa_admin1)");
        System.out.println("get the class passwords from the roles script. Change them after setup.");
        return new HashMap<>();
    }

    private static boolean handleLogin() {
        Profile profile = enterProfile();
        if (profile == null) {
            return startupCheck();
        }
        Database database = new Database();
        try {
            Connection conn = connectToDatabase(profile, database);
            // The password was only needed to connect; don't keep it for the whole session.
            Session.startSession(new Profile(profile.getUsername(), ""), conn);
            System.out.println("Logged in successfully as " + Session.roleLabel() + ".");
        } catch (SQLException e) {
            System.out.println("Login failed: " + e.getMessage());
            if (e.getErrorCode() == 1049) {
                System.out.println("The database doesn't exist on this machine yet.");
                if (askYesNo("Set it up now?")) {
                    // Exit only if the user chose Exit; cancelling just returns to login.
                    return runSetup() != SETUP_FAILED;
                }
            } else {
                System.out.println("Check the username and password. If the database was never set up,");
                System.out.println("leave the username empty to go back to the setup question.");
            }
        }
        return true;
    }

    private static void handleStaffMenu() {
        boolean back = false;
        while (!back) {
            System.out.println("");
            System.out.println("Staff accounts:");
            System.out.println("[ 1 ] : List");
            System.out.println("[ 2 ] : Create");
            System.out.println("[ 3 ] : Delete");
            System.out.println("[ 4 ] : Reset Password");
            System.out.println("[ 0 ] : Back");
            System.out.print("Choice: ");
            String c = s.nextLine().trim();
            try {
                switch (c) {
                    case "1":
                        listStaff();
                        break;
                    case "2":
                        handleCreateStaff();
                        break;
                    case "3":
                        handleDeleteStaff();
                        break;
                    case "4":
                        handleResetPassword();
                        break;
                    case "0":
                        back = true;
                        break;
                    default:
                        System.out.println("Invalid choice");
                }
            } catch (SQLException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    private static void listStaff() throws SQLException {
        Connection conn = Session.getInstance().getConnection();
        String sql = "SELECT USER, DEFAULT_ROLE_USER FROM mysql.default_roles "
                   + "WHERE HOST = 'localhost' "
                   + "AND DEFAULT_ROLE_USER IN ('edsa_operator','edsa_supervisor','edsa_admin') "
                   + "ORDER BY DEFAULT_ROLE_USER, USER";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            System.out.println("");
            System.out.printf("%-20s %s%n", "Username", "Role");
            while (rs.next()) {
                System.out.printf("%-20s %s%n", rs.getString(1), rs.getString(2));
            }
        }
    }

    private static void handleCreateStaff() throws SQLException {
        System.out.print("New username: ");
        String user = s.nextLine().trim();
        if (!user.matches(USERNAME_PATTERN)) {
            System.out.println("Username: 3-16 chars, lowercase letters/digits/underscore.");
            return;
        }

        System.out.print("Role [1] operator  [2] supervisor: ");
        String choice = s.nextLine().trim();
        String role;
        if (choice.equals("1")) {
            role = "edsa_operator";
        } else if (choice.equals("2")) {
            role = "edsa_supervisor";
        } else {
            System.out.println("Invalid role.");
            return;
        }

        String pw = readSecret("Password: ");
        if (pw.isEmpty()) {
            System.out.println("Password can't be empty. Account not created.");
            return;
        }

        Connection conn = Session.getInstance().getConnection();
        // user matches USERNAME_PATTERN and role is one of two constants, so they are safe to
        // concatenate. The password is bound as a parameter, so it needs no manual escaping.
        try (PreparedStatement ps = conn.prepareStatement(
                "CREATE USER '" + user + "'@'localhost' IDENTIFIED BY ?")) {
            ps.setString(1, pw);
            ps.execute();
        }
        try (Statement st = conn.createStatement()) {
            st.execute("GRANT '" + role + "' TO '" + user + "'@'localhost'");
            st.execute("SET DEFAULT ROLE '" + role + "' TO '" + user + "'@'localhost'");
        } catch (SQLException e) {
            // Don't leave a half-configured account behind.
            try (Statement cleanup = conn.createStatement()) {
                cleanup.execute("DROP USER IF EXISTS '" + user + "'@'localhost'");
            } catch (SQLException ignored) {
                // Report the original failure below.
            }
            throw e;
        }
        System.out.println("Created " + user + " as " + role + ".");
    }

    private static void handleDeleteStaff() throws SQLException {
        System.out.print("Username to delete: ");
        String user = s.nextLine().trim();
        if (!user.matches(USERNAME_PATTERN)) {
            System.out.println("Invalid Username.");
            return;
        }
        if (user.equals(Session.getInstance().getUserProfile().getUsername())) {
            System.out.println("You can't delete your own account.");
            return;
        }

        Connection conn = Session.getInstance().getConnection();

        String role = null;
        String find = "SELECT DEFAULT_ROLE_USER FROM mysql.default_roles "
                    + "WHERE USER = ? AND HOST = 'localhost' "
                    + "AND DEFAULT_ROLE_USER IN ('edsa_operator','edsa_supervisor','edsa_admin')";
        try (PreparedStatement ps = conn.prepareStatement(find)) {
            ps.setString(1, user);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) role = rs.getString(1);
            }
        }
        if (role == null) {
            System.out.println("No staff account named '" + user + "'.");
            return;
        }

        if (role.equals("edsa_admin")) {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery(
                     "SELECT COUNT(*) FROM mysql.default_roles "
                   + "WHERE DEFAULT_ROLE_USER = 'edsa_admin' AND HOST = 'localhost'")) {
                rs.next();
                if (rs.getInt(1) <= 1) {
                    System.out.println("That is the last admin account, so it can't be deleted.");
                    return;
                }
            }
        }

        System.out.print("Type YES to delete " + user + " (" + role + "): ");
        if (!s.nextLine().trim().equals("YES")) {
            System.out.println("Cancelled.");
            return;
        }

        try (Statement st = conn.createStatement()) {
            st.execute("DROP USER '" + user + "'@'localhost'");
        }
        System.out.println("Deleted " + user + ".");
    }

    private static String askNewPassword() {
        String first = readSecret("New password: ");
        if (first.isEmpty()) {
            System.out.println("Password can't be empty. Password unchanged.");
            return null;
        }
        String second = readSecret("Confirm new password: ");
        if (!first.equals(second)) {
            System.out.println("The passwords don't match. Password unchanged.");
            return null;
        }
        return first;
    }

    /**
     * Checks a password by actually authenticating with it on a throwaway connection,
     * since the session no longer keeps a copy of it.
     */
    private static boolean verifyCurrentPassword(String username, String password) {
        try (Connection test = DriverManager.getConnection(new Database().getURL(), username, password)) {
            return test.isValid(5);
        } catch (SQLException e) {
            return false;
        }
    }

    private static void changeOwnPassword() {
        Profile profile = Session.getInstance().getUserProfile();
        Connection conn = Session.getInstance().getConnection();

        String current = readSecret("Current password: ");
        if (!verifyCurrentPassword(profile.getUsername(), current)) {
            System.out.println("Wrong current password. Nothing was changed.");
            return;
        }

        String newPw = askNewPassword();
        if (newPw == null) return;

        try (PreparedStatement ps = conn.prepareStatement("ALTER USER USER() IDENTIFIED BY ?")) {
            ps.setString(1, newPw);
            ps.execute();
        } catch (SQLException e) {
            System.out.println("Could not change the password: " + e.getMessage());
            return;
        }

        // Same connection stays open; the new password isn't kept in memory.
        Session.startSession(new Profile(profile.getUsername(), ""), conn);
        System.out.println("Your password was changed.");
    }

    private static void handleResetPassword() throws SQLException {
        System.out.print("Username to reset: ");
        String user = s.nextLine().trim();
        if (!user.matches(USERNAME_PATTERN)) {
            System.out.println("Not a valid staff username.");
            return;
        }
        if (user.equals(Session.getInstance().getUserProfile().getUsername())) {
            System.out.println("That's your own account. Use Change Password from the main menu.");
            return;
        }

        Connection conn = Session.getInstance().getConnection();

        String find = "SELECT 1 FROM mysql.default_roles "
                    + "WHERE USER = ? AND HOST = 'localhost' "
                    + "AND DEFAULT_ROLE_USER IN ('edsa_operator','edsa_supervisor','edsa_admin')";
        boolean isStaff;
        try (PreparedStatement ps = conn.prepareStatement(find)) {
            ps.setString(1, user);
            try (ResultSet rs = ps.executeQuery()) {
                isStaff = rs.next();
            }
        }
        if (!isStaff) {
            System.out.println("No staff account named '" + user + "'.");
            return;
        }

        String newPw = askNewPassword();
        if (newPw == null) return;

        try (PreparedStatement ps = conn.prepareStatement(
                "ALTER USER '" + user + "'@'localhost' IDENTIFIED BY ?")) {
            ps.setString(1, newPw);
            ps.execute();
        }
        System.out.println("Password reset for " + user + ".");
    }

    private static void handleRecords() {
        int choice = recordMenu();
        Connection conn = Session.getInstance().getConnection();

        try {
            switch (choice) {
                case 1:
                    new PointRecords(conn, s).run();
                    break;
                case 2:
                    DeviceRecords deviceRecords = new DeviceRecords(conn, s);
                    deviceRecords.run();
                    break;
                case 3:
                    CountPeriodRecords countPeriodRecords = new CountPeriodRecords(conn, s);
                    countPeriodRecords.run();
                    break;
                case 4:
                    VehCountRecords vehCountRecords = new VehCountRecords(conn, s);
                    vehCountRecords.run();
                    break;
                case 5:
                    RadarCalRecords radarCalRecords = new RadarCalRecords(conn, s);
                    radarCalRecords.run();
                    break;
                case 6:
                    new VehClassGuideRecords(conn, s).run();
                    break;
                default:
                    System.out.println("Invalid choice");
            }
        } catch (Exception e) {
            System.out.println("Error retrieving records: " + e.getMessage());
        }
    }

    private static void handleReports() {
        int choice = reportMenu();
        Connection conn = Session.getInstance().getConnection();

        try {
            switch (choice) {
                case 1:
                    PointCountsReport pointReport = new PointCountsReport(conn);
                    pointReport.run(s);
                    break;
                case 2:
                    DeviceReport report = new DeviceReport(conn);
                    report.run(s);
                    break;
                case 3:
                    CICReport CICreport = new CICReport(conn);
                    CICreport.run();
                    break;
                case 4:
                    VehCountReport vehCountReport = new VehCountReport(conn);
                    vehCountReport.run(s);
                    break;
                default:
                    System.out.println("Invalid choice");
            }
        } catch (Exception e) {
            System.out.println("Error retrieving reports: " + e.getMessage());
        }
    }

    public static int mainMenu() {
        System.out.println("Choose an option (" + Session.roleLabel() + "): ");
        if (Session.isAdmin()) {
            System.out.println("[ 1 ] : Manage Staff Accounts");
        } else {
            System.out.println("[ 1 ] : Check Records");
            System.out.println("[ 2 ] : Check Reports");
        }

        System.out.println("[ 3 ] : Change Password");
        System.out.println("[ 4 ] : Switch Account");
        System.out.println("[ 5 ] : Quit App");

        return readInt();
    }

    public static int recordMenu() {
        System.out.println("");
        System.out.println("Choose records to check: ");
        System.out.println("[ 1 ] : Points");
        System.out.println("[ 2 ] : Device");
        System.out.println("[ 3 ] : CountPeriod");
        System.out.println("[ 4 ] : VehCount");
        System.out.println("[ 5 ] : RadarCal");
        System.out.println("[ 6 ] : VehClassGuide");

        return readInt();
    }

    public static int reportMenu() {
        System.out.println("");
        System.out.println("Choose report to check: ");
        System.out.println("[ 1 ] : Completed Traffic Counts by Monitoring Point");
        System.out.println("[ 2 ] : Device Counting Participation");
        System.out.println("[ 3 ] : Completed Interval Coverage");
        System.out.println("[ 4 ] : Classified Vehicle Volumes");
        System.out.println("[ 5 ] : Radar Calibration");

        return readInt();
    }

    public static Profile enterProfile() {
        System.out.println("");
        System.out.println("Log in.");
        System.out.print("Enter username: ");
        String username = s.nextLine();
        if (username.trim().isEmpty()) {
            return null;
        }
        String password = readSecret("Enter password: ");

        return new Profile(username, password);
    }

    public static Connection connectToDatabase(Profile profile, Database database) throws SQLException {
        return DriverManager.getConnection(database.getURL(), profile.getUsername(), profile.getPassword());
    }
}