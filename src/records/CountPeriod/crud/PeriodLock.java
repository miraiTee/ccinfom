
package records.CountPeriod.crud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;

import records.CountPeriod.CountPeriod;
import records.CountPeriod.Direction;
import records.CountPeriod.Method;
import records.CountPeriod.PeriodNo;
import records.CountPeriod.Status;

public final class PeriodLock {

    private PeriodLock() {}

    public static final class Rejected extends RuntimeException {
        public Rejected(String message) {
            super(message);
        }
    }

    @FunctionalInterface
    public interface SqlAction {
        void run() throws SQLException;
    }

    /**
     * Executes an operation in its own transaction.
     */
    public static void inTransaction(
            Connection conn,
            SqlAction action
    ) throws SQLException {

        if (!conn.getAutoCommit()) {
            throw new IllegalStateException(
                    "Already inside a transaction."
            );
        }

        try {
            conn.setAutoCommit(false);
            action.run();
            conn.commit();

        } catch (SQLException | RuntimeException e) {
            try {
                conn.rollback();
            } catch (SQLException rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            throw e;

        } finally {
            conn.setAutoCommit(true);
        }
    }

    /**
     * Locks the parent period and returns its status.
     */
    public static String lock(
            Connection conn,
            String periodNo
    ) throws SQLException {

        if (conn.getAutoCommit()) {
            throw new IllegalStateException(
                    "lock() must be called inside a transaction."
            );
        }

        String sql = """
                SELECT status
                FROM countperiod
                WHERE periodno = ?
                FOR UPDATE
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, periodNo);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("status") : null;
            }
        }
    }

    /**
     * Locks the parent period and returns its complete record.
     * Used when the caller needs metadata and revision information.
     */
    public static CountPeriod lockPeriod(
            Connection conn,
            String periodNo
    ) throws SQLException {

        if (conn.getAutoCommit()) {
            throw new IllegalStateException(
                    "lockPeriod() must be called inside a transaction."
            );
        }

        String sql = """
                SELECT periodno, pointno, directn, startat, endat,
                       method, devno, status, notes, revno
                FROM countperiod
                WHERE periodno = ?
                FOR UPDATE
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, periodNo);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }

                Timestamp start = rs.getTimestamp("startat");
                Timestamp end = rs.getTimestamp("endat");

                if (start == null || end == null) {
                    throw new SQLException(
                            "Counting period has a missing start or end time."
                    );
                }

                return new CountPeriod(
                        new PeriodNo(rs.getString("periodno")),
                        rs.getString("pointno"),
                        Direction.valueOf(rs.getString("directn")),
                        start.toLocalDateTime(),
                        end.toLocalDateTime(),
                        Method.valueOf(rs.getString("method")),
                        rs.getString("devno"),
                        Status.valueOf(rs.getString("status")),
                        rs.getString("notes"),
                        rs.getInt("revno")
                );
            }
        }
    }

    /**
     * Locks the parent and rejects unless it is still Draft.
     * Use for Member 4 count creation, updating and deletion.
     */
    public static void requireDraft(
            Connection conn,
            String periodNo
    ) throws SQLException {

        String status = lock(conn, periodNo);

        if (status == null) {
            throw new Rejected(
                    "Period not found: " + periodNo
            );
        }

        if (!Status.Draft.name().equals(status)) {
            throw new Rejected(
                    "The period is no longer a Draft (status: "
                    + status + ")."
            );
        }
    }
}
