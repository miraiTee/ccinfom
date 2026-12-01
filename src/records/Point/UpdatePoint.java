package records.Point;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Scanner;

/** Controlled updates: details (with a boundary check) and activation, both guarded by revno. */
public class UpdatePoint {
    private final Connection conn;
    private final Scanner s;

    public UpdatePoint(Connection conn, Scanner s) {
        this.conn = conn;
        this.s = s;
    }

    // ------------------------------------------------------------------ details

    public void editDetails() throws SQLException {
        List<String[]> barangays = PointDao.barangays(conn);
        if (barangays.isEmpty()) {
            System.out.println("No barangays are registered, so a point cannot be edited.");
            return;
        }

        MonitoringPoint loaded = new PointSearch(conn, s).run(true);
        if (loaded == null) {
            return;
        }
        int loadedRevNo = loaded.revNo();   // the copy the operator is looking at

        System.out.println("\nEditing point " + loaded.pointNo() + " (the reference itself can never be changed).");
        PointSearch.printSummary(loaded);

        String name = PointInput.askKeep(s, "Point name", loaded.name(),
                CreatePoint.NAME_MIN, CreatePoint.NAME_MAX);
        if (name == null) {
            System.out.println("Edit cancelled.");
            return;
        }
        String brgyCode = PointInput.chooseBarangay(s, barangays, loaded.brgyCode());
        if (brgyCode == null) {
            System.out.println("Edit cancelled.");
            return;
        }
        String landmark = PointInput.askKeep(s, "Landmark", loaded.landmark(),
                CreatePoint.LANDMARK_MIN, CreatePoint.LANDMARK_MAX);
        if (landmark == null) {
            System.out.println("Edit cancelled.");
            return;
        }
        String coverage = PointInput.askKeep(s, "Coverage", loaded.coverage(),
                CreatePoint.COVERAGE_MIN, CreatePoint.COVERAGE_MAX);
        if (coverage == null) {
            System.out.println("Edit cancelled.");
            return;
        }

        boolean nameChanged = !name.equals(loaded.name());
        boolean locationChanged = !brgyCode.equals(loaded.brgyCode())
                || !landmark.equals(loaded.landmark())
                || !coverage.equals(loaded.coverage());
        if (!nameChanged && !locationChanged) {
            System.out.println("No changes to save.");
            return;
        }

        // Boundary protection: historical counts keep their meaning, so a material change needs a new point.
        if (locationChanged) {
            int periods = PointDao.periodCount(conn, loaded.pointNo());
            System.out.println("\nYou changed the barangay, landmark or coverage. This point has " + periods
                    + " count period(s) whose meaning is tied to the current boundary.");
            if (!PointInput.yes(s, "Is this ONLY a wording correction that keeps the same physical counting boundary?")) {
                System.out.println("A material change in counting coverage needs a NEW point reference, so the");
                System.out.println("historical periods keep their original meaning. Nothing was saved.");
                System.out.println("Create a new point for the new boundary and, if this one is retired, set it inactive.");
                return;
            }
        }

        if (!PointInput.confirm(s, "Type SAVE to confirm: ", "SAVE")) {
            System.out.println("Edit cancelled.");
            return;
        }

        boolean original = true;
        try {
            original = conn.getAutoCommit();
            conn.setAutoCommit(false);

            String sql = "UPDATE point SET pointnam = ?, brgycode = ?, landmark = ?, coverage = ?, revno = revno + 1 "
                    + "WHERE pointno = ? AND revno = ?";
            int rows;
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, name);
                stmt.setString(2, brgyCode);
                stmt.setString(3, landmark);
                stmt.setString(4, coverage);
                stmt.setString(5, loaded.pointNo());
                stmt.setInt(6, loadedRevNo);
                rows = stmt.executeUpdate();
            }
            if (rows != 1) {
                conn.rollback();
                PointDao.explainRejectedWrite(conn, loaded.pointNo(), loadedRevNo);
                return;
            }
            conn.commit();
            System.out.println("\nPoint updated. Revision is now " + (loadedRevNo + 1) + ".");
        } catch (SQLException e) {
            PointDao.rollbackQuietly(conn);
            if (e.getErrorCode() == PointDao.ERR_PARENT_MISSING) {
                System.out.println("Not saved: that barangay no longer exists in the register.");
            } else {
                System.out.println("Not saved: " + e.getMessage());
            }
        } finally {
            PointDao.restoreAutoCommit(conn, original);
        }
    }

    // ------------------------------------------------------------------ active flag

    public void setActive() throws SQLException {
        MonitoringPoint loaded = new PointSearch(conn, s).run(true);
        if (loaded == null) {
            return;
        }
        PointSearch.printSummary(loaded);

        System.out.print("\nNew value for active: type 1 (active) or 0 (inactive), anything else cancels: ");
        String input = s.nextLine().trim();
        if (!input.equals("0") && !input.equals("1")) {
            System.out.println("Cancelled.");
            return;
        }
        int newActive = Integer.parseInt(input);
        if (newActive == loaded.active()) {
            System.out.println("The point is already active = " + newActive + ". No change.");
            return;
        }
        if (newActive == 0) {
            System.out.println("Setting active = 0 blocks NEW period creation for this point.");
            System.out.println("Every existing period and count is kept.");
        }
        if (!PointInput.confirm(s, "Type SAVE to set active = " + newActive + ": ", "SAVE")) {
            System.out.println("Cancelled.");
            return;
        }

        boolean original = true;
        try {
            original = conn.getAutoCommit();
            conn.setAutoCommit(false);
            int rows;
            try (PreparedStatement stmt = conn.prepareStatement(
                    "UPDATE point SET active = ?, revno = revno + 1 WHERE pointno = ? AND revno = ?")) {
                stmt.setInt(1, newActive);
                stmt.setString(2, loaded.pointNo());
                stmt.setInt(3, loaded.revNo());
                rows = stmt.executeUpdate();
            }
            if (rows != 1) {
                conn.rollback();
                PointDao.explainRejectedWrite(conn, loaded.pointNo(), loaded.revNo());
                return;
            }
            conn.commit();
            System.out.println("Point " + loaded.pointNo() + " is now active = " + newActive
                    + " (revision " + (loaded.revNo() + 1) + ").");
        } catch (SQLException e) {
            PointDao.rollbackQuietly(conn);
            System.out.println("Not saved: " + e.getMessage());
        } finally {
            PointDao.restoreAutoCommit(conn, original);
        }
    }
}
