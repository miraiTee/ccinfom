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
import records.VehCount.VehCountRecords;
import reports.CompletedPoint.CICReport;
import reports.DeviceReport.DeviceReport;
import reports.PointCounts.PointCountsReport;


public class App {

    public static Scanner s = new Scanner(System.in);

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
                    case 3: changeOwnPassword(); break;
                    case 4: Session.getInstance().invalidate(); break;
                    case 5:
                        if (Session.isAuthenticated()) {
                            Session.getInstance().invalidate();
                        }
                        running = false;
                        break;
                    default: System.out.println("Invalid choice");
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Input helpers
    // ------------------------------------------------------------------

    /** Reads a menu number. Returns -1 for anything that isn't a number. */
    private static int readInt() {
        System.out.print("Choice: ");
        String line = s.nextLine().trim();
        try {
            return Integer.parseInt(line);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * Reads a password without showing it when a real console is available.
     * IDEs usually have no console, so it falls back to visible typing there.
     * Run from a terminal (java App) to see the hiding work.
     */
    private static String readSecret(String prompt) {
        java.io.Console console = System.console();
        if (console != null) {
            char[] pw = console.readPassword(prompt);
            return pw == null ? "" : new String(pw);
        }
        System.out.print(prompt);
        return s.nextLine();
    }

    // ------------------------------------------------------------------
    // Startup: is the database already set up on this machine?
    // ------------------------------------------------------------------

    private static final int SETUP_OK = 0;
    private static final int SETUP_CANCELLED = 1;
    private static final int SETUP_FAILED = 2;

    /**
     * Asked once at startup.
     *  - Already set up: go straight to the login prompt.
     *  - Not set up: build the database, roles and staff accounts, then go to login.
     *
     * @return true to continue to login, false to exit the app
     */
    private static boolean startupCheck() {
        System.out.println("");
        if (askYesNo("Is the database already set up on this machine?")) {
            return true;
        }
        return runSetup();
    }

    /**
     * Runs setup until it works. Cancelling goes back to the startup question.
     * If setup fails, asks whether to try again, continue to login, or exit,
     * so a failed build never slides silently into the login prompt.
     *
     * @return true to continue to login, false to exit the app
     */
    private static boolean runSetup() {
        while (true) {
            int result = handleSetup();
            if (result == SETUP_OK) return true;
            if (result == SETUP_CANCELLED) return startupCheck();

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

            if (c.equals("2")) return true;
            if (c.equals("3")) return false;
            // "1": loop and try setup again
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

    /**
     * Asks for an existing MySQL superuser (such as root) to build the database,
     * roles and staff accounts. Leave the username empty to cancel.
     *
     * @return SETUP_OK, SETUP_CANCELLED (empty username) or SETUP_FAILED (error)
     */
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
     * Asked only when the database has to be built. The passwords go into the
     * initial staff accounts and are never stored in the repo.
     */
    private static Map<String, String> promptStaffPasswords() {
        System.out.println("");
        System.out.println("Staff accounts (edsa_operator1, edsa_supervisor1, edsa_admin1)");
        System.out.println("get the class passwords from the roles script. Change them after setup.");
        return new HashMap<>();
    }

    private static String askPassword(String account) {
        while (true) {
            String pw = readSecret("Password for " + account + ": ");
            if (!pw.isEmpty()) return pw;
            System.out.println("Password can't be empty.");
        }
    }

    /**
     * @return true to keep the app running, false if the user chose Exit
     *         from the setup menu
     */
    private static boolean handleLogin() {
        Profile profile = enterProfile();
        if (profile == null) {
            // Empty username: go back to the "is the database set up?" question
            return startupCheck();
        }
        Database database = new Database();
        try {
            Connection conn = DriverManager.getConnection(database.getURL(), profile.getUsername(), profile.getPassword());
            Session.startSession(profile, conn);
            System.out.println("Logged in successfully as " + Session.roleLabel() + ".");
        } catch (SQLException e) {
            System.out.println("Login failed: " + e.getMessage());
            if (e.getErrorCode() == 1049) {
                // 1049 = unknown database: the account works but the database is missing
                System.out.println("The database doesn't exist on this machine yet.");
                if (askYesNo("Set it up now?")) {
                    return runSetup();
                }
            } else {
                System.out.println("Check the username and password. If the database was never set up,");
                System.out.println("leave the username empty to go back to the setup question.");
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // Staff account management (admin only)
    // ------------------------------------------------------------------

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
                    case "1": listStaff(); break;
                    case "2": handleCreateStaff(); break;
                    case "3": handleDeleteStaff(); break;
                    case "4": handleResetPassword(); break;
                    case "0": back = true; break;
                    default: System.out.println("Invalid choice");
                }
            } catch (SQLException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /** Lists only accounts that hold one of the three app roles. */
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

    /**
     * Creates a MySQL account with the operator or supervisor role. Admin accounts
     * can't be created here; the only admin comes from the setup script.
     * CREATE USER can't take ? placeholders for the account name, so the username
     * is validated against a strict pattern and the role comes from a fixed list.
     */
    private static void handleCreateStaff() throws SQLException {
        System.out.print("New username: ");
        String user = s.nextLine().trim();
        if (!user.matches("[a-z][a-z0-9_]{2,15}")) {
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
            System.out.println("Invalid role. Nothing was created.");
            return;
        }

        String pw = readSecret("Password: ").replace("\\", "\\\\").replace("'", "''");

        Connection conn = Session.getInstance().getConnection();
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE USER '" + user + "'@'localhost' IDENTIFIED BY '" + pw + "'");
            st.execute("GRANT '" + role + "' TO '" + user + "'@'localhost'");
            st.execute("SET DEFAULT ROLE '" + role + "' TO '" + user + "'@'localhost'");
        }
        System.out.println("Created " + user + " as " + role + ".");
    }

    /**
     * Deletes a staff account. Guards: only accounts holding one of the app roles,
     * never the account in use, never the last admin, and a typed confirmation.
     */
    private static void handleDeleteStaff() throws SQLException {
        System.out.print("Username to delete: ");
        String user = s.nextLine().trim();
        if (!user.matches("[a-z][a-z0-9_]{2,15}")) {
            System.out.println("Not a valid staff username.");
            return;
        }
        if (user.equals(Session.getInstance().getUserProfile().getUsername())) {
            System.out.println("You can't delete the account you're logged in with.");
            return;
        }

        Connection conn = Session.getInstance().getConnection();

        // Only accounts that hold one of our roles can be deleted here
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

        // Never remove the last admin, or nobody can manage accounts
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

    // ------------------------------------------------------------------
    // Passwords
    // ------------------------------------------------------------------

    /** Escapes a password for use inside a single-quoted SQL string. */
    private static String escapeSql(String value) {
        return value.replace("\\", "\\\\").replace("'", "''");
    }

    /**
     * Asks for a new password twice.
     *
     * @return the new password, or null if it was empty or the two didn't match
     */
    private static String askNewPassword() {
        String first = readSecret("New password: ");
        if (first.isEmpty()) {
            System.out.println("Password can't be empty. Nothing was changed.");
            return null;
        }
        String second = readSecret("Confirm new password: ");
        if (!first.equals(second)) {
            System.out.println("The passwords don't match. Nothing was changed.");
            return null;
        }
        return first;
    }

    /**
     * Any role can change its own password. The current password is checked
     * first, so a terminal left logged in can't be used to change it.
     */
    private static void changeOwnPassword() {
        Profile profile = Session.getInstance().getUserProfile();
        Connection conn = Session.getInstance().getConnection();

        String current = readSecret("Current password: ");
        if (!current.equals(profile.getPassword())) {
            System.out.println("Wrong current password. Nothing was changed.");
            return;
        }

        String newPw = askNewPassword();
        if (newPw == null) return;

        try (Statement st = conn.createStatement()) {
            st.execute("ALTER USER USER() IDENTIFIED BY '" + escapeSql(newPw) + "'");
        } catch (SQLException e) {
            System.out.println("Could not change the password: " + e.getMessage());
            return;
        }

        // Keep the session in step with the new password (same open connection)
        Session.startSession(new Profile(profile.getUsername(), newPw), conn);
        System.out.println("Your password was changed.");
    }

    /**
     * Admin only. Resets another staff account's password, for example when it
     * was forgotten. Only accounts holding one of the app roles can be reset;
     * use Change My Password for the account you're logged in with.
     */
    private static void handleResetPassword() throws SQLException {
        System.out.print("Username to reset: ");
        String user = s.nextLine().trim();
        if (!user.matches("[a-z][a-z0-9_]{2,15}")) {
            System.out.println("Not a valid staff username.");
            return;
        }
        if (user.equals(Session.getInstance().getUserProfile().getUsername())) {
            System.out.println("That's your own account. Use Change My Password from the main menu.");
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

        try (Statement st = conn.createStatement()) {
            st.execute("ALTER USER '" + user + "'@'localhost' IDENTIFIED BY '" + escapeSql(newPw) + "'");
        }
        System.out.println("Password reset for " + user + ".");
    }

    // ------------------------------------------------------------------

    private static void handleRecords() {
        int choice = recordMenu();
        Connection conn = Session.getInstance().getConnection();

        try {
            switch (choice) {
                case 1:
                    new PointRecords(conn, s).run();
                    break;
                case 2:
                    // devices
                    DeviceRecords deviceRecords = new DeviceRecords(conn, s);
                    deviceRecords.run();
                    break;
                case 3:
                    CountPeriodRecords countPeriodRecords = new CountPeriodRecords(conn);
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
                default: System.out.println("Invalid choice");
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
                    // Device Counting Participation
                    DeviceReport report = new DeviceReport(conn);
                    report.run(s);
                    break;
                case 3:
                    CICReport CICreport = new CICReport(conn);
                    CICreport.run();
                    break;
                case 4:
                    // Classified Vehicle Volumes
                    break;
                default: System.out.println("Invalid choice");
            }
        } catch (Exception e) {
            System.out.println("Error retrieving reports: " + e.getMessage());
        }
    }

    public static int mainMenu(){
        System.out.println("");
        System.out.println("Choose an option (" + Session.roleLabel() + "): ");
        if (Session.isAdmin()) {
            System.out.println("[ 1 ] : Manage Staff Accounts");
        } else {
            System.out.println("[ 1 ] : Check Records");
            System.out.println("[ 2 ] : Check Reports");
        }
        System.out.println("[ 3 ] : Change My Password");
        System.out.println("[ 4 ] : Switch Account");
        System.out.println("[ 5 ] : Quit App");

        return readInt();
    }

    public static int recordMenu(){
        System.out.println("");
        System.out.println("Choose records to check: ");
        System.out.println("[ 1 ] : Points");
        System.out.println("[ 2 ] : Device");
        System.out.println("[ 3 ] : CountPeriod");
        System.out.println("[ 4 ] : VehCount");
        System.out.println("[ 5 ] : RadarCal");

        return readInt();
    }

    public static int reportMenu(){
        System.out.println("");
        System.out.println("Choose report to check: ");
        System.out.println("[ 1 ] : Completed Traffic Counts by Monitoring Point");
        System.out.println("[ 2 ] : Device Counting Participation");
        System.out.println("[ 3 ] : Completed Interval Coverage");
        System.out.println("[ 4 ] : Classified Vehicle Volumes");

        return readInt();
    }

    /** Returns null if the username is left empty. */
    public static Profile enterProfile(){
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