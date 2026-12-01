package records.Point;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Scanner;

/** Delete an erroneous point. Only allowed when it has zero count periods; periods/counts are never touched. */
public class DeletePoint {
    private final Connection conn;
    private final Scanner s;

    public DeletePoint(Connection conn, Scanner s) {
        this.conn = conn;
        this.s = s;
    }

    public void run() throws SQLException {
        MonitoringPoint loaded = new PointSearch(conn, s).run(true);
        if (loaded == null) {
            return;
        }
        PointSearch.printSummary(loaded);

        int periods = PointDao.periodCount(conn, loaded.pointNo());
        if (periods > 0) {
            System.out.println("\nCannot delete: " + periods + " count period(s) reference this point.");
            System.out.println("This module never deletes periods or counts. If the point is retired,");
            System.out.println("set it inactive instead.");
            return;
        }

        System.out.println("\nDeletion is only for points entered in error.");
        if (!PointInput.confirm(s, "Type DELETE to permanently remove " + loaded.pointNo() + ": ", "DELETE")) {
            System.out.println("Deletion cancelled.");
            return;
        }

        boolean original = true;
        try {
            original = conn.getAutoCommit();
            conn.setAutoCommit(false);

            // Re-check inside the transaction; the foreign key is the final guard if a period appears meanwhile.
            if (PointDao.periodCount(conn, loaded.pointNo()) > 0) {
                conn.rollback();
                System.out.println("Not deleted: a count period was just created for this point.");
                return;
            }
            int rows;
            try (PreparedStatement stmt = conn.prepareStatement(
                    "DELETE FROM point WHERE pointno = ? AND revno = ?")) {
                stmt.setString(1, loaded.pointNo());
                stmt.setInt(2, loaded.revNo());
                rows = stmt.executeUpdate();
            }
            if (rows != 1) {
                conn.rollback();
                PointDao.explainRejectedWrite(conn, loaded.pointNo(), loaded.revNo());
                return;
            }
            conn.commit();
            System.out.println("Point " + loaded.pointNo() + " deleted.");
        } catch (SQLException e) {
            PointDao.rollbackQuietly(conn);
            if (e.getErrorCode() == PointDao.ERR_PARENT_REFERENCED) {
                System.out.println("Not deleted: the database refused it because count periods reference this point.");
            } else {
                System.out.println("Not deleted: " + e.getMessage());
            }
        } finally {
            PointDao.restoreAutoCommit(conn, original);
        }
    }
}
