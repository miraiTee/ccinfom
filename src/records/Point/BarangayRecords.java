package records.Point;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/**
 * Shared barangay register. A barangay name lives in exactly one row, so renaming it (with a revno check)
 * changes the name shown on every point that uses the code.
 */
public class BarangayRecords {
    private final Connection conn;
    private final Scanner s;

    public BarangayRecords(Connection conn, Scanner s) {
        this.conn = conn;
        this.s = s;
    }

    public void run() {
        while (true) {
            System.out.println("\n========== BARANGAY REGISTER ==========");
            System.out.println("[ 1 ] List barangays");
            System.out.println("[ 2 ] Add barangay");
            System.out.println("[ 3 ] Rename barangay");
            System.out.println("[ 0 ] Back");
            try {
                switch (PointInput.askInt(s, "Enter choice: ")) {
                    case 1 -> list();
                    case 2 -> add();
                    case 3 -> rename();
                    case 0 -> {
                        return;
                    }
                    default -> System.out.println("Invalid choice.");
                }
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
            }
        }
    }

    /** {code, name, revno, number of points using it} */
    private List<String[]> load() throws SQLException {
        List<String[]> rows = new ArrayList<>();
        String sql = "SELECT b.brgycode, b.brgyname, b.revno, COUNT(p.pointno) AS pts "
                + "FROM barangay b LEFT JOIN point p ON p.brgycode = b.brgycode "
                + "GROUP BY b.brgycode, b.brgyname, b.revno ORDER BY b.brgycode";
        try (PreparedStatement stmt = conn.prepareStatement(sql); ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                rows.add(new String[] { rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4) });
            }
        }
        return rows;
    }

    private List<String[]> list() throws SQLException {
        List<String[]> rows = load();
        if (rows.isEmpty()) {
            System.out.println("No barangays registered yet.");
            return rows;
        }
        System.out.printf("%-4s | %-8s | %-30s | %-8s | %s%n", "#", "brgycode", "brgyname", "revision", "points using it");
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            System.out.printf("%-4d | %-8s | %-30s | %-8s | %s%n", i + 1, r[0], r[1], r[2], r[3]);
        }
        return rows;
    }

    private void add() throws SQLException {
        System.out.print("New barangay code, up to 8 letters/digits (/cancel to abort): ");
        String code = PointInput.clean(s.nextLine());
        if (code.equalsIgnoreCase(PointInput.CANCEL)) {
            return;
        }
        if (!code.matches("[A-Za-z0-9]{1,8}")) {
            System.out.println("Use 1-8 letters or digits, with no spaces.");
            return;
        }
        code = code.toUpperCase();

        List<String[]> existing = load();
        for (String[] r : existing) {
            if (r[0].equalsIgnoreCase(code)) {
                System.out.println("Code " + code + " already exists as \"" + r[1] + "\". Use Rename to change its name.");
                return;
            }
        }
        String name = PointInput.ask(s, "Barangay name", 2, 80);
        if (name == null) {
            return;
        }
        for (String[] r : existing) {
            if (r[1].equalsIgnoreCase(name)) {
                System.out.println("Code " + r[0] + " already uses the name \"" + r[1] + "\".");
                if (!PointInput.confirm(s, "Type YES to register " + code + " with the same name anyway: ", "YES")) {
                    return;
                }
            }
        }

        write("INSERT INTO barangay (brgycode, brgyname, revno) VALUES (?, ?, 1)", code, name, null,
                "Barangay " + code + " added.");
    }

    private void rename() throws SQLException {
        List<String[]> rows = list();
        if (rows.isEmpty()) {
            return;
        }
        int n = PointInput.askInt(s, "Number of the barangay to rename (0 to cancel): ");
        if (n < 1 || n > rows.size()) {
            System.out.println("Cancelled.");
            return;
        }
        String[] loaded = rows.get(n - 1);          // revision the operator is looking at
        int loadedRev = Integer.parseInt(loaded[2]);

        String name = PointInput.askKeep(s, "Barangay name", loaded[1], 2, 80);
        if (name == null || name.equals(loaded[1])) {
            System.out.println("No change saved.");
            return;
        }
        System.out.println("This renames " + loaded[0] + " for all " + loaded[3] + " point(s) that use it.");
        if (!PointInput.confirm(s, "Type SAVE to confirm: ", "SAVE")) {
            System.out.println("Cancelled.");
            return;
        }
        write("UPDATE barangay SET brgyname = ?, revno = revno + 1 WHERE brgycode = ? AND revno = ?",
                name, loaded[0], loadedRev, "Barangay " + loaded[0] + " renamed to \"" + name + "\".");
    }

    /** Runs one INSERT (revCheck null) or revno-checked UPDATE in a transaction. */
    private void write(String sql, String a, String b, Integer revCheck, String successMessage) throws SQLException {
        boolean original = conn.getAutoCommit();
        try {
            conn.setAutoCommit(false);
            int rows;
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, a);
                stmt.setString(2, b);
                if (revCheck != null) {
                    stmt.setInt(3, revCheck);
                }
                rows = stmt.executeUpdate();
            }
            if (rows != 1) {
                conn.rollback();
                System.out.println("Nothing was saved: the barangay was changed or removed by someone else. "
                        + "Reload the list and try again.");
                return;
            }
            conn.commit();
            System.out.println(successMessage);
        } catch (SQLException e) {
            PointDao.rollbackQuietly(conn);
            System.out.println("Not saved: " + e.getMessage());
        } finally {
            PointDao.restoreAutoCommit(conn, original);
        }
    }
}
