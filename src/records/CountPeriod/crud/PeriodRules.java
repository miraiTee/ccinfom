package records.CountPeriod.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Rules shared by the create / read / update screens, so they cannot drift apart.
 *
 * A device is eligible for an interval when it
 *  - is active (only when assigning it; see isDeviceValidForCompletion), and
 *  - is not assigned to another (overlapping) period.
 *
 * Calibration is deliberately NOT checked here. A failed calibration inactivates the device
 * in Member 2's save, and reactivation is an authorized staff decision, so "active" already
 * carries the eligibility decision.
 */
final class PeriodRules {
    static final Duration PERIOD_LENGTH = Duration.ofMinutes(15);

    private PeriodRules() {
    }

    // Parameters: 1 = period to ignore ("" for none), 2 = interval end, 3 = interval start
    private static final String ELIGIBLE_SQL = """
            SELECT d.devno, d.devtype, m.mfrname, d.serialno
            FROM device d
            JOIN manufacturer m ON m.mfrcode = d.mfrcode
            WHERE 1 = 1
              %ACTIVE%
              AND NOT EXISTS (
                  SELECT 1 FROM countperiod cp
                  WHERE cp.devno = d.devno
                    AND cp.periodno <> ?
                    AND cp.startat < ?
                    AND cp.endat > ?
              )
            """;

    private static String eligibleSql(boolean requireActive) {
        return ELIGIBLE_SQL.replace("%ACTIVE%", requireActive ? "AND d.active = 1" : "");
    }

    private static void bindInterval(PreparedStatement stmt, LocalDateTime startAt,
            String excludePeriodNo) throws SQLException {
        stmt.setString(1, excludePeriodNo);
        stmt.setTimestamp(2, Timestamp.valueOf(startAt.plus(PERIOD_LENGTH)));
        stmt.setTimestamp(3, Timestamp.valueOf(startAt));
    }

    /** The database's current time: the single business clock for all operators. */
    static LocalDateTime now(Connection conn) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("SELECT NOW()");
             ResultSet rs = stmt.executeQuery()) {
            rs.next();
            return rs.getTimestamp(1).toLocalDateTime();
        }
    }

    /** Devices usable for the interval starting at startAt, as {devno, label}. No locking. */
    static List<String[]> eligibleDevices(Connection conn, LocalDateTime startAt,
            String excludePeriodNo) throws SQLException {
        List<String[]> devices = new ArrayList<>();

        try (PreparedStatement stmt = conn.prepareStatement(eligibleSql(true) + " ORDER BY d.devno")) {
            bindInterval(stmt, startAt, excludePeriodNo);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    devices.add(new String[] {
                            rs.getString("devno"),
                            rs.getString("devno") + " - " + rs.getString("devtype")
                                    + ", " + rs.getString("mfrname")
                                    + ", S/N " + rs.getString("serialno")
                    });
                }
            }
        }
        return devices;
    }

    /** For ASSIGNING a device (create / edit): it must be active now and free for the interval. */
    static boolean isDeviceEligible(Connection conn, String devNo, LocalDateTime startAt,
            String excludePeriodNo, boolean lock) throws SQLException {
        return checkDevice(conn, devNo, startAt, excludePeriodNo, lock, true);
    }

    /**
     * For COMPLETING a period that already has the device: only overlap is checked, not
     * whether the device is still active today (retiring a device must not strand old drafts).
     */
    static boolean isDeviceValidForCompletion(Connection conn, String devNo, LocalDateTime startAt,
            String excludePeriodNo, boolean lock) throws SQLException {
        return checkDevice(conn, devNo, startAt, excludePeriodNo, lock, false);
    }

    private static boolean checkDevice(Connection conn, String devNo, LocalDateTime startAt,
            String excludePeriodNo, boolean lock, boolean requireActive) throws SQLException {
        if (lock) {
            String lockSql = "SELECT 1 FROM device WHERE devno = ?"
                    + (requireActive ? " AND active = 1" : "") + " FOR UPDATE";
            try (PreparedStatement l = conn.prepareStatement(lockSql)) {
                l.setString(1, devNo);
                try (ResultSet rs = l.executeQuery()) {
                    if (!rs.next()) {
                        return false;
                    }
                }
            }
        }

        try (PreparedStatement stmt = conn.prepareStatement(
                eligibleSql(requireActive) + " AND d.devno = ?")) {
            bindInterval(stmt, startAt, excludePeriodNo);
            stmt.setString(4, devNo);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Every vehicle category, in the guide's own order (used for the worksheet). */
    static List<String> allClasses(Connection conn) throws SQLException {
        return readClasses(conn, "SELECT vehclass FROM vehclassguide ORDER BY vehclass");
    }

    /** Categories that must have a valid count before a period can be completed. */
    static List<String> requiredClasses(Connection conn) throws SQLException {
        return readClasses(conn,
                "SELECT vehclass FROM vehclassguide WHERE required = 1 ORDER BY vehclass");
    }

    private static List<String> readClasses(Connection conn, String sql) throws SQLException {
        List<String> classes = new ArrayList<>();

        try (PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                classes.add(rs.getString("vehclass"));
            }
        }

        if (classes.isEmpty()) {
            throw new SQLException("No vehicle categories found in vehclassguide.");
        }
        return classes;
    }
}