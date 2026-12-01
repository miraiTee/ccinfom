package records.CountPeriod.crud;

import app.Session;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;
import records.CountPeriod.Status;

public class DeletePeriods {
    private final Connection conn;
    private final Scanner s;

    public DeletePeriods(Connection conn, Scanner s) {
        this.conn = conn;
        this.s = s;
    }

    public void run() {
        if (!Session.requireSupervisor("delete a period")) {
            return;
        }
        try {
            if (!showPeriods()) {
                return;
            }

            System.out.print("Enter the period reference to delete: ");
            String periodNo = s.nextLine().trim().toUpperCase();

            if (periodNo.isEmpty()) {
                System.out.println("Period reference cannot be empty.");
                return;
            }

            deleteDraftPeriod(periodNo);
        } catch (SQLException e) {
            System.out.println("Could not delete period: " + e.getMessage());
        }
    }

    private boolean showPeriods() throws SQLException {
        String sql = """
                SELECT p.periodno,
                    p.pointno,
                    p.directn,
                    p.startat,
                    p.status
                FROM countperiod p
                WHERE p.status = 'Draft'
                AND NOT EXISTS (
                    SELECT 1
                    FROM vehcount v
                    WHERE v.periodno = p.periodno
                )
                ORDER BY p.periodno
                """;

        try (PreparedStatement stmt = conn.prepareStatement(sql);
            ResultSet rs = stmt.executeQuery()) {

            System.out.printf("%-20s | %-8s | %-12s | %-23s | %s%n",
                    "periodno", "pointno", "directn", "startat", "status");
            System.out.println("---------------------|----------|--------------|"
                    + "-------------------------|-----------");

            boolean found = false;
            while (rs.next()) {
                found = true;
                System.out.printf("%-20s | %-8s | %-12s | %-23s | %s%n",
                        rs.getString("periodno"),
                        rs.getString("pointno"),
                        rs.getString("directn"),
                        rs.getString("startat"),
                        rs.getString("status"));
            }

            if (!found) {
                System.out.println("No Draft periods without category rows found.");
            }

            return found;
        }
    }


    private void deleteDraftPeriod(String periodNo) throws SQLException {
        // Look first, without holding a lock, so the operator can confirm what they are deleting.
        String[] summary = getSummary(periodNo, false);
        String problem = deletionProblem(summary, periodNo, false);

        if (problem != null) {
            System.out.println(problem);
            return;
        }

        System.out.printf("Delete period %s (point %s, %s, starts %s, %s)? Type DELETE to confirm: ",
                periodNo, summary[1], summary[2], summary[3], summary[0]);

        if (!"DELETE".equals(s.nextLine().trim())) {
            System.out.println("Deletion cancelled.");
            return;
        }

        boolean originalAutoCommit = conn.getAutoCommit();

        try {
            conn.setAutoCommit(false);

            // Lock and check again: things may have changed while the operator was typing.
            String[] locked = getSummary(periodNo, true);
            String lockedProblem = deletionProblem(locked, periodNo, true);

            if (lockedProblem != null) {
                System.out.println(lockedProblem);
                conn.rollback();
                return;
            }

            String sql = "DELETE FROM countperiod WHERE periodno = ? AND status = ?";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, periodNo);
                stmt.setString(2, Status.Draft.name());

                if (stmt.executeUpdate() != 1) {
                    conn.rollback();
                    System.out.println("Period was not deleted.");
                    return;
                }
            }

            conn.commit();
            System.out.println("Draft period deleted: " + periodNo);

        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(originalAutoCommit);
        }
    }

    private String deletionProblem(String[] summary, String periodNo, boolean lock)
            throws SQLException {
        if (summary == null) {
            return "Period not found: " + periodNo;
        }

        if (!Status.Draft.name().equals(summary[0])) {
            return "Only Draft periods can be deleted. Current status: " + summary[0];
        }

        if (hasCategoryRows(periodNo, lock)) {
            return "This period has category rows. Resolve them through the count-entry "
                    + "workflow before deleting the period.";
        }

        return null;
    }

    // returns {status, pointno, directn, startat}, or null if the period does not exist
    private String[] getSummary(String periodNo, boolean lock) throws SQLException {
        String sql = """
                SELECT status, pointno, directn, startat
                FROM countperiod
                WHERE periodno = ?
                """ + (lock ? "FOR UPDATE" : "");

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, periodNo);

            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new String[] {
                        rs.getString("status"),
                        rs.getString("pointno"),
                        rs.getString("directn"),
                        rs.getString("startat")
                };
            }
        }
    }

    private boolean hasCategoryRows(String periodNo, boolean lock) throws SQLException {
        String sql = "SELECT 1 FROM vehcount WHERE periodno = ?" + (lock ? " FOR UPDATE" : "");

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, periodNo);

            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }
}