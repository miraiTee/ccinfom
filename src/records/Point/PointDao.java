package records.Point;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Shared database lookups for the point screens. All values are bound as parameters. */
final class PointDao {
    static final String SELECT =
            "SELECT p.pointno, p.pointnam, p.brgycode, b.brgyname, p.landmark, p.coverage, p.active, p.revno "
                    + "FROM point p JOIN barangay b ON b.brgycode = p.brgycode ";

    static final int ERR_DUPLICATE = 1062;
    static final int ERR_PARENT_REFERENCED = 1451;
    static final int ERR_PARENT_MISSING = 1452;

    private PointDao() {
    }

    static MonitoringPoint map(ResultSet rs) throws SQLException {
        return new MonitoringPoint(
                rs.getString("pointno"), rs.getString("pointnam"),
                rs.getString("brgycode"), rs.getString("brgyname"),
                rs.getString("landmark"), rs.getString("coverage"),
                rs.getInt("active"), rs.getInt("revno"));
    }

    /** Fresh copy of one point, or null if it does not exist. */
    static MonitoringPoint find(Connection conn, String pointNo) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(SELECT + "WHERE p.pointno = ?")) {
            stmt.setString(1, pointNo);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    static List<MonitoringPoint> all(Connection conn) throws SQLException {
        List<MonitoringPoint> list = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(SELECT + "ORDER BY p.pointnam ASC, p.pointno ASC");
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        }
        return list;
    }

    /** {brgycode, brgyname} pairs. */
    static List<String[]> barangays(Connection conn) throws SQLException {
        List<String[]> list = new ArrayList<>();
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT brgycode, brgyname FROM barangay ORDER BY brgycode");
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                list.add(new String[] { rs.getString(1), rs.getString(2) });
            }
        }
        return list;
    }

    static int periodCount(Connection conn, String pointNo) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("SELECT COUNT(*) FROM countperiod WHERE pointno = ?")) {
            stmt.setString(1, pointNo);
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    static void rollbackQuietly(Connection conn) {
        try {
            conn.rollback();
        } catch (SQLException ignored) {
            // the original error is what gets reported
        }
    }

    static void restoreAutoCommit(Connection conn, boolean value) {
        try {
            conn.setAutoCommit(value);
        } catch (SQLException ignored) {
            // connection unusable anyway
        }
    }

    /** Explains why a zero-row write happened: the point is gone, or someone else changed it first. */
    static void explainRejectedWrite(Connection conn, String pointNo, int loadedRevNo) throws SQLException {
        MonitoringPoint now = find(conn, pointNo);
        if (now == null) {
            System.out.println("Nothing was saved: point " + pointNo + " no longer exists.");
        } else {
            System.out.println("Nothing was saved: point " + pointNo + " was changed by someone else "
                    + "(you loaded revision " + loadedRevNo + ", it is now revision " + now.revNo() + "). "
                    + "Reload the record and try again.");
        }
    }
}
