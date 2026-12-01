
package records.CountPeriod.crud;

import app.Session;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Scanner;
import java.util.function.BooleanSupplier;
import records.CountPeriod.CountPeriod;
import records.CountPeriod.Direction;
import records.CountPeriod.Method;
import records.CountPeriod.PeriodLock;
import records.CountPeriod.PeriodLock.Rejected;
import records.CountPeriod.PeriodNo;
import records.CountPeriod.Status;

public class UpdatePeriods {

    private static final int MAX_NOTES = 255;
    private static final Duration PERIOD_LENGTH = PeriodRules.PERIOD_LENGTH;

    private static final String SELECT_COLS =
            "SELECT periodno, pointno, directn, startat, endat, "
            + "method, devno, status, notes, revno FROM countperiod ";

    private final Connection conn;
    private final Scanner s;
    private final BooleanSupplier correctionAuthorized;

    public UpdatePeriods(Connection conn, Scanner s) {
        this(conn, s, Session::isSupervisor);
    }

    public UpdatePeriods(
            Connection conn,
            Scanner s,
            BooleanSupplier correctionAuthorized
    ) {
        this.conn = conn;
        this.s = s;
        this.correctionAuthorized = correctionAuthorized;
    }

    private void inTransaction(PeriodLock.SqlAction action)
            throws SQLException {
        PeriodLock.inTransaction(conn, action);
    }

    // -----------------------------------------------------------------
    // Main menu
    // -----------------------------------------------------------------

    public void run() {
        while (true) {
            boolean isSupervisor = correctionAuthorized.getAsBoolean();

            System.out.println("\nPeriod management");
            System.out.println("[1] View and manage drafts");

            if (isSupervisor) {
                System.out.println("[2] Review correction requests");
            } else {
                System.out.println("[2] Request correction review");
            }

            System.out.println("[0] Exit");

            try {
                int choice = readInt("Choose an option: ");

                switch (choice) {
                    case 1 -> manageDrafts();

                    case 2 -> {
                        if (isSupervisor) {
                            reviewCorrectionRequests();
                        } else {
                            requestCorrection();
                        }
                    }

                    case 0 -> {
                        return;
                    }

                    default -> System.out.println("Invalid selection.");
                }

            } catch (NoSuchElementException e) {
                System.out.println(
                        "No more input; leaving period management."
                );
                return;

            } catch (SQLException | IllegalArgumentException | Rejected e) {
                System.out.println(
                        "Could not complete operation: " + e.getMessage()
                );
            }
        }
    }

    // -----------------------------------------------------------------
    // Draft management
    // -----------------------------------------------------------------

    private void manageDrafts() throws SQLException {
        List<CountPeriod> drafts = getPeriodsByStatus(Status.Draft);

        if (drafts.isEmpty()) {
            System.out.println("There are no draft periods.");
            return;
        }

        System.out.println("\nDraft periods:");

        for (int i = 0; i < drafts.size(); i++) {
            CountPeriod p = drafts.get(i);

            System.out.printf(
                    "[%d] %s | %s | %s | Revision %d%n",
                    i + 1,
                    p.getPeriodNo(),
                    p.getPointNo(),
                    p.getStartAt(),
                    p.getRevNo()
            );
        }

        int selected = readInt("Select a period (0 to cancel): ");

        if (selected == 0) {
            return;
        }

        if (selected < 1 || selected > drafts.size()) {
            System.out.println("Invalid selection.");
            return;
        }

        CountPeriod chosen = drafts.get(selected - 1);

        String periodNo = chosen.getPeriodNo().toString();
        int seenRevNo = chosen.getRevNo();

        System.out.println("\nSelected period:");
        displayPeriod(chosen);

        System.out.println("[1] Edit method/device");
        System.out.println("[2] Lock in as Completed");
        System.out.println("[0] Leave as Draft");

        switch (readInt("Choose an action: ")) {
            case 1 -> editDraft(periodNo, seenRevNo);
            case 2 -> lockInDraft(periodNo, seenRevNo);
            case 0 -> System.out.println("Period left as Draft.");
            default -> System.out.println(
                    "Invalid selection; period left unchanged."
            );
        }
    }

    private void editDraft(String periodNo, int seenRevNo)
            throws SQLException {

        CountPeriod current = getPeriod(periodNo);

        if (!isStillDraftAtRevision(current, seenRevNo)) {
            return;
        }

        if (!endMatchesStart(current)) {
            System.out.println(
                    "This period's end is not exactly 15 minutes after "
                    + "its start; fix the data before editing."
            );
            return;
        }

        Method newMethod = chooseMethod();
        String newDeviceNo = null;

        if (newMethod == Method.Device) {
            newDeviceNo = chooseEligibleDevice(current);

            if (newDeviceNo == null) {
                return;
            }
        }

        if (newMethod == current.getMethod()
                && Objects.equals(newDeviceNo, current.getDevNo())) {
            System.out.println("No changes to save.");
            return;
        }

        String newNotes = current.getNotes();

        if (!Objects.equals(newDeviceNo, current.getDevNo())) {
            System.out.print(
                    "Note explaining the device change ("
                    + (current.getDevNo() == null
                            ? "-" : current.getDevNo())
                    + " -> "
                    + (newDeviceNo == null ? "-" : newDeviceNo)
                    + "): "
            );

            String note = s.nextLine().trim();

            if (note.isEmpty()) {
                System.out.println(
                        "A note is required when the device changes."
                );
                return;
            }

            newNotes = appendNote(current.getNotes(), note);

            if (newNotes.length() > MAX_NOTES) {
                System.out.println(
                        "Existing notes plus this note exceed "
                        + MAX_NOTES + " characters. Shorten the note."
                );
                return;
            }
        }

        if (!confirm("Save changes? Type SAVE to confirm: ", "SAVE")) {
            System.out.println("Update cancelled.");
            return;
        }

        final Method methodToSave = newMethod;
        final String deviceToSave = newDeviceNo;
        final String notesToSave = newNotes;

        inTransaction(() -> {
            CountPeriod period = getAndLockPeriod(periodNo);

            requireDraftAtRevision(period, seenRevNo);

            if (!endMatchesStart(period)) {
                throw new Rejected(
                        "This period's end is not exactly 15 minutes "
                        + "after its start; fix the data before editing."
                );
            }

            if (deviceToSave != null
                    && !PeriodRules.isDeviceEligible(
                            conn,
                            deviceToSave,
                            period.getStartAt(),
                            periodNo,
                            true
                    )) {
                throw new Rejected(
                        "That device is no longer eligible. Try again."
                );
            }

            String sql = """
                    UPDATE countperiod
                    SET method = ?,
                        devno = ?,
                        notes = ?,
                        revno = revno + 1
                    WHERE periodno = ?
                      AND status = ?
                      AND revno = ?
                    """;

            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, methodToSave.name());
                stmt.setString(2, deviceToSave);
                stmt.setString(3, notesToSave);
                stmt.setString(4, periodNo);
                stmt.setString(5, Status.Draft.name());
                stmt.setInt(6, seenRevNo);

                if (stmt.executeUpdate() != 1) {
                    throw new Rejected(
                            "Period was changed by someone else. "
                            + "Reload and try again."
                    );
                }
            }
        });

        System.out.println(
                "Draft updated; revision number increased."
        );
    }

    private void lockInDraft(String periodNo, int seenRevNo)
            throws SQLException {

        CountPeriod current = getPeriod(periodNo);

        if (!isStillDraftAtRevision(current, seenRevNo)) {
            return;
        }

        periodReadyToComplete(current, false);
        countsAreCompleteAndValid(periodNo, false);

        if (!confirm(
                "Lock this period in as Completed? Type LOCK to confirm: ",
                "LOCK"
        )) {
            System.out.println("Period left as Draft.");
            return;
        }

        inTransaction(() -> {
            CountPeriod period = getAndLockPeriod(periodNo);

            requireDraftAtRevision(period, seenRevNo);

            periodReadyToComplete(period, true);
            countsAreCompleteAndValid(periodNo, true);

            String sql = """
                    UPDATE countperiod
                    SET status = ?,
                        revno = revno + 1
                    WHERE periodno = ?
                      AND status = ?
                      AND revno = ?
                    """;

            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, Status.Completed.name());
                stmt.setString(2, periodNo);
                stmt.setString(3, Status.Draft.name());
                stmt.setInt(4, seenRevNo);

                if (stmt.executeUpdate() != 1) {
                    throw new Rejected(
                            "Period was changed by someone else. "
                            + "Reload and try again."
                    );
                }
            }
        });

        System.out.println("Period locked in as Completed.");
    }

    private static void requireDraftAtRevision(
            CountPeriod period,
            int seenRevNo
    ) {
        if (period == null || period.getStatus() != Status.Draft) {
            throw new Rejected("The period is no longer a Draft.");
        }

        if (period.getRevNo() != seenRevNo) {
            throw new Rejected(
                    "The period was changed by someone else. "
                    + "Reload and try again."
            );
        }
    }

    private boolean isStillDraftAtRevision(
            CountPeriod period,
            int seenRevNo
    ) {
        if (period == null || period.getStatus() != Status.Draft) {
            System.out.println("The period is no longer a Draft.");
            return false;
        }

        if (period.getRevNo() != seenRevNo) {
            System.out.println(
                    "The period was changed by someone else. "
                    + "Reload and try again."
            );
            return false;
        }

        return true;
    }

    // -----------------------------------------------------------------
    // Operator: submit correction request
    // -----------------------------------------------------------------

    private void requestCorrection() throws SQLException {
        if (!Session.isAuthenticated() || Session.isSupervisor()) {
            System.out.println(
                    "Only authenticated operators can submit correction requests."
            );
            return;
        }

        String sql = SELECT_COLS + """
                WHERE status = 'Completed'
                AND NOT EXISTS (
                    SELECT 1
                    FROM periodcorrection pc
                    WHERE pc.periodno = countperiod.periodno
                      AND pc.status = 'Pending'
                )
                ORDER BY startat DESC
                """;

        List<CountPeriod> periods = new ArrayList<>();

        try (PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                periods.add(readPeriod(rs));
            }
        }

        if (periods.isEmpty()) {
            System.out.println(
                    "There are no completed periods available "
                    + "for correction requests."
            );
            return;
        }

        System.out.println(
                "\nCompleted periods available for correction:"
        );

        for (int i = 0; i < periods.size(); i++) {
            CountPeriod p = periods.get(i);

            System.out.printf(
                    "[%d] %s | %s | %s | %s | Revision %d%n",
                    i + 1,
                    p.getPeriodNo(),
                    p.getPointNo(),
                    p.getDirectn(),
                    p.getStartAt(),
                    p.getRevNo()
            );
        }

        int choice = readInt("Select a period (0 to cancel): ");

        if (choice == 0) {
            return;
        }

        if (choice < 1 || choice > periods.size()) {
            System.out.println("Invalid selection.");
            return;
        }

        CountPeriod selected = periods.get(choice - 1);

        String periodNo = selected.getPeriodNo().toString();
        int requestedRevision = selected.getRevNo();

        System.out.println("\nSelected period:");
        displayPeriod(selected);

        System.out.print(
                "Enter the reason for requesting correction: "
        );

        String note = s.nextLine().trim();

        if (note.isEmpty() || note.length() > MAX_NOTES) {
            System.out.println(
                    "A reason is required and cannot exceed "
                    + MAX_NOTES + " characters."
            );
            return;
        }

        if (!confirm(
                "Submit correction request? Type SUBMIT: ",
                "SUBMIT"
        )) {
            System.out.println("Request cancelled.");
            return;
        }

        String requestedBy = Session.getInstance()
                .getUserProfile()
                .getUsername();

        final int[] generatedCorrectionNo = {-1};

        inTransaction(() -> {
            // Lock the parent period first.
            CountPeriod period = getAndLockPeriod(periodNo);

            if (period == null
                    || period.getStatus() != Status.Completed) {
                throw new Rejected(
                        "The selected period is no longer Completed."
                );
            }

            // Ensure the period has not changed since it was displayed.
            if (period.getRevNo() != requestedRevision) {
                throw new Rejected(
                        "The period has changed. Reload and try again."
                );
            }

            // Prevent multiple pending requests for the same period.
            String checkSql = """
                    SELECT correctionno
                    FROM periodcorrection
                    WHERE periodno = ?
                      AND status = 'Pending'
                    LIMIT 1
                    """;

            try (PreparedStatement stmt =
                    conn.prepareStatement(checkSql)) {

                stmt.setString(1, periodNo);

                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        throw new Rejected(
                                "This period already has a pending "
                                + "correction request."
                        );
                    }
                }
            }

            // correctionno is generated by AUTO_INCREMENT.
            String insertSql = """
                    INSERT INTO periodcorrection (
                        periodno,
                        revno,
                        requestedby,
                        note
                    )
                    VALUES (?, ?, ?, ?)
                    """;

            try (PreparedStatement stmt = conn.prepareStatement(
                    insertSql,
                    Statement.RETURN_GENERATED_KEYS
            )) {
                stmt.setString(1, periodNo);
                stmt.setInt(2, period.getRevNo());
                stmt.setString(3, requestedBy);
                stmt.setString(4, note);

                if (stmt.executeUpdate() != 1) {
                    throw new Rejected(
                            "Could not submit correction request."
                    );
                }

                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException(
                                "Could not retrieve correction request number."
                        );
                    }

                    generatedCorrectionNo[0] = keys.getInt(1);
                }
            }
        });

        System.out.println(
                "Correction request submitted successfully."
        );
        System.out.println(
                "Request reference: " + generatedCorrectionNo[0]
        );
        System.out.println("Status: Pending");
    }

    // -----------------------------------------------------------------
    // Supervisor: review correction requests
    // -----------------------------------------------------------------

    private void reviewCorrectionRequests() throws SQLException {
        if (!Session.isAuthenticated() || !Session.isSupervisor()) {
            System.out.println(
                    "Only authenticated supervisors can review requests."
            );
            return;
        }

        String sql = """
                SELECT correctionno,
                       periodno,
                       revno,
                       requestedby,
                       requestdate,
                       note
                FROM periodcorrection
                WHERE status = 'Pending'
                ORDER BY requestdate ASC
                """;

        List<String[]> requests = new ArrayList<>();

        try (PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                requests.add(new String[]{
                        String.valueOf(rs.getInt("correctionno")),
                        rs.getString("periodno"),
                        String.valueOf(rs.getInt("revno")),
                        rs.getString("requestedby"),
                        rs.getString("requestdate"),
                        rs.getString("note")
                });
            }
        }

        if (requests.isEmpty()) {
            System.out.println(
                    "There are no pending correction requests."
            );
            return;
        }

        System.out.println("\nPending correction requests:");

        for (int i = 0; i < requests.size(); i++) {
            String[] r = requests.get(i);

            System.out.printf(
                    "[%d] Request: %s | Period: %s | "
                    + "Requested by: %s | Date: %s%n",
                    i + 1,
                    r[0],
                    r[1],
                    r[3],
                    r[4]
            );
        }

        int choice = readInt("Select a request (0 to cancel): ");

        if (choice == 0) {
            return;
        }

        if (choice < 1 || choice > requests.size()) {
            System.out.println("Invalid selection.");
            return;
        }

        String[] selected = requests.get(choice - 1);

        int correctionNo = Integer.parseInt(selected[0]);
        String periodNo = selected[1];
        int requestedRevision = Integer.parseInt(selected[2]);

        System.out.println("\nCorrection request details:");
        System.out.println("Request: " + correctionNo);
        System.out.println("Period: " + periodNo);
        System.out.println(
                "Period revision at request: " + requestedRevision
        );
        System.out.println("Requested by: " + selected[3]);
        System.out.println("Request date: " + selected[4]);
        System.out.println("Reason: " + selected[5]);

        CountPeriod period = getPeriod(periodNo);

        if (period == null) {
            System.out.println(
                    "Associated period no longer exists."
            );
            return;
        }

        System.out.println("\nAssociated period:");
        displayPeriod(period);

        System.out.println("\n[1] Approve request");
        System.out.println("[2] Reject request");
        System.out.println("[0] Cancel");

        int decision = readInt("Choose a decision: ");

        if (decision == 0) {
            return;
        }

        if (decision != 1 && decision != 2) {
            System.out.println("Invalid selection.");
            return;
        }

        String reviewer = Session.getInstance()
                .getUserProfile()
                .getUsername();

        String newStatus =
                decision == 1 ? "Approved" : "Rejected";

        String confirmation =
                decision == 1 ? "APPROVE" : "REJECT";

        if (decision == 1) {
            System.out.println(
                    "Approving this request will reopen "
                    + "the period as Draft."
            );
        }

        if (!confirm(
                "Type " + confirmation + " to confirm: ",
                confirmation
        )) {
            System.out.println("Review cancelled.");
            return;
        }

        inTransaction(() -> {
            // 1. Lock the parent period first.
            CountPeriod lockedPeriod = getAndLockPeriod(periodNo);

            if (lockedPeriod == null
                    || lockedPeriod.getStatus() != Status.Completed) {
                throw new Rejected(
                        "The associated period is no longer Completed."
                );
            }

            // 2. Lock and verify the correction request.
            String requestSql = """
                    SELECT periodno, revno, status
                    FROM periodcorrection
                    WHERE correctionno = ?
                    FOR UPDATE
                    """;

            try (PreparedStatement stmt =
                    conn.prepareStatement(requestSql)) {

                stmt.setInt(1, correctionNo);

                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) {
                        throw new Rejected(
                                "Correction request no longer exists."
                        );
                    }

                    if (!periodNo.equals(rs.getString("periodno"))
                            || !"Pending".equals(rs.getString("status"))) {
                        throw new Rejected(
                                "This correction request has already "
                                + "been processed."
                        );
                    }

                    // A stale request must not reopen a changed period.
                    // However, the supervisor can still reject it.
                    if (decision == 1
                            && (rs.getInt("revno") != requestedRevision
                            || lockedPeriod.getRevNo()
                                    != requestedRevision)) {
                        throw new Rejected(
                                "The period revision has changed "
                                + "since this request was submitted."
                        );
                    }
                }
            }

            // 3. Reopen the period only if approved.
            if (decision == 1) {
                String updatePeriod = """
                        UPDATE countperiod
                        SET status = ?,
                            revno = revno + 1
                        WHERE periodno = ?
                          AND status = ?
                          AND revno = ?
                        """;

                try (PreparedStatement stmt =
                        conn.prepareStatement(updatePeriod)) {

                    stmt.setString(1, Status.Draft.name());
                    stmt.setString(2, periodNo);
                    stmt.setString(3, Status.Completed.name());
                    stmt.setInt(4, requestedRevision);

                    if (stmt.executeUpdate() != 1) {
                        throw new Rejected(
                                "Could not reopen the period."
                        );
                    }
                }
            }

            // 4. Record the supervisor's decision.
            String updateRequest = """
                    UPDATE periodcorrection
                    SET status = ?,
                        reviewedby = ?,
                        reviewdate = CURRENT_TIMESTAMP
                    WHERE correctionno = ?
                      AND status = 'Pending'
                    """;

            try (PreparedStatement stmt =
                    conn.prepareStatement(updateRequest)) {

                stmt.setString(1, newStatus);
                stmt.setString(2, reviewer);
                stmt.setInt(3, correctionNo);

                if (stmt.executeUpdate() != 1) {
                    throw new Rejected(
                            "Could not update correction request."
                    );
                }
            }
        });

        if (decision == 1) {
            System.out.println(
                    "Correction approved. Period reopened as Draft."
            );
        } else {
            System.out.println(
                    "Correction rejected. Period remains Completed."
            );
        }
    }

    // -----------------------------------------------------------------
    // Period validation
    // -----------------------------------------------------------------

    private boolean endMatchesStart(CountPeriod p) {
        return Duration.between(
                p.getStartAt(),
                p.getEndAt()
        ).equals(PERIOD_LENGTH);
    }

    private void periodReadyToComplete(
            CountPeriod p,
            boolean lock
    ) throws SQLException {

        if (!endMatchesStart(p)) {
            throw new Rejected(
                    "Cannot complete: end must be exactly "
                    + "15 minutes after start."
            );
        }

        if (p.getEndAt().isAfter(PeriodRules.now(conn))) {
            throw new Rejected(
                    "Cannot complete: this interval has not finished yet."
            );
        }

        if (p.getMethod() == Method.Device) {
            if (p.getDevNo() == null) {
                throw new Rejected(
                        "Cannot complete: the Device method requires a device."
                );
            }

            if (!PeriodRules.isDeviceValidForCompletion(
                    conn,
                    p.getDevNo(),
                    p.getStartAt(),
                    p.getPeriodNo().toString(),
                    lock
            )) {
                throw new Rejected(
                        "Cannot complete: device " + p.getDevNo()
                        + " overlaps another period."
                );
            }

        } else if (p.getDevNo() != null) {
            throw new Rejected(
                    "Cannot complete: a Manual period must not have a device."
            );
        }
    }

    private void countsAreCompleteAndValid(
            String periodNo,
            boolean lock
    ) throws SQLException {

        List<String> required = PeriodRules.requiredClasses(conn);
        Map<String, Long> counts = new HashMap<>();

        String sql =
                "SELECT vehclass, vehicles FROM vehcount WHERE periodno = ?"
                + (lock ? " FOR UPDATE" : "");

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, periodNo);

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    long v = rs.getLong("vehicles");

                    counts.put(
                            rs.getString("vehclass"),
                            rs.wasNull() ? null : v
                    );
                }
            }
        }

        List<String> missing = new ArrayList<>();
        List<String> invalid = new ArrayList<>();

        for (String cls : required) {
            if (!counts.containsKey(cls)) {
                missing.add(cls);
            } else if (counts.get(cls) == null
                    || counts.get(cls) < 0) {
                invalid.add(cls);
            }
        }

        if (!missing.isEmpty()) {
            throw new Rejected(
                    "Cannot complete: "
                    + (required.size() - missing.size())
                    + " of " + required.size()
                    + " vehicle categories recorded. Missing: "
                    + missing
            );
        }

        if (!invalid.isEmpty()) {
            throw new Rejected(
                    "Cannot complete: blank or negative counts for "
                    + invalid
            );
        }
    }

    // -----------------------------------------------------------------
    // Database retrieval
    // -----------------------------------------------------------------

    private List<CountPeriod> getPeriodsByStatus(Status status)
            throws SQLException {

        List<CountPeriod> periods = new ArrayList<>();

        String sql =
                SELECT_COLS + "WHERE status = ? ORDER BY startat";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, status.name());

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    periods.add(readPeriod(rs));
                }
            }
        }

        return periods;
    }

    private CountPeriod getPeriod(String periodNo)
            throws SQLException {

        String sql = SELECT_COLS + "WHERE periodno = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, periodNo);

            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? readPeriod(rs) : null;
            }
        }
    }

    // Must be called inside inTransaction.
    private CountPeriod getAndLockPeriod(String periodNo)
            throws SQLException {

        String sql =
                SELECT_COLS + "WHERE periodno = ? FOR UPDATE";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, periodNo);

            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? readPeriod(rs) : null;
            }
        }
    }

    private CountPeriod readPeriod(ResultSet rs)
            throws SQLException {

        return new CountPeriod(
                new PeriodNo(rs.getString("periodno")),
                rs.getString("pointno"),
                Direction.valueOf(rs.getString("directn")),
                toDateTime(rs, "startat"),
                toDateTime(rs, "endat"),
                Method.valueOf(rs.getString("method")),
                rs.getString("devno"),
                Status.valueOf(rs.getString("status")),
                rs.getString("notes"),
                rs.getInt("revno")
        );
    }

    private LocalDateTime toDateTime(
            ResultSet rs,
            String column
    ) throws SQLException {

        Timestamp ts = rs.getTimestamp(column);

        if (ts == null) {
            throw new SQLException(
                    "Period " + rs.getString("periodno")
                    + " has no " + column + " value."
            );
        }

        return ts.toLocalDateTime();
    }

    // -----------------------------------------------------------------
    // User input and display helpers
    // -----------------------------------------------------------------

    private Method chooseMethod() {
        Method[] methods = Method.values();

        while (true) {
            System.out.println("Select counting method:");

            for (int i = 0; i < methods.length; i++) {
                System.out.println(
                        "[" + (i + 1) + "] " + methods[i]
                );
            }

            int choice = readInt("Enter choice: ");

            if (choice >= 1 && choice <= methods.length) {
                return methods[choice - 1];
            }

            System.out.println("Invalid method selection.");
        }
    }

    private String chooseEligibleDevice(CountPeriod period)
            throws SQLException {

        List<String[]> eligible = PeriodRules.eligibleDevices(
                conn,
                period.getStartAt(),
                period.getPeriodNo().toString()
        );

        if (eligible.isEmpty()) {
            System.out.println(
                    "No eligible devices are available for this interval."
            );
            return null;
        }

        while (true) {
            System.out.println("Select device (0 to cancel):");

            for (int i = 0; i < eligible.size(); i++) {
                System.out.println(
                        "[" + (i + 1) + "] " + eligible.get(i)[1]
                );
            }

            int choice = readInt("Enter choice: ");

            if (choice == 0) {
                System.out.println("Cancelled.");
                return null;
            }

            if (choice >= 1 && choice <= eligible.size()) {
                return eligible.get(choice - 1)[0];
            }

            System.out.println("Invalid device selection.");
        }
    }

    private void displayPeriod(CountPeriod p) {
        System.out.println("Period: " + p.getPeriodNo());
        System.out.println("Point: " + p.getPointNo());
        System.out.println("Direction: " + p.getDirectn());
        System.out.println("Start: " + p.getStartAt());
        System.out.println("End: " + p.getEndAt());
        System.out.println("Method: " + p.getMethod());
        System.out.println(
                "Device: " + (p.getDevNo() == null ? "-" : p.getDevNo())
        );
        System.out.println("Status: " + p.getStatus());
        System.out.println("Revision: " + p.getRevNo());
        System.out.println(
                "Notes: " + (p.getNotes() == null ? "-" : p.getNotes())
        );
    }

    private String appendNote(String existing, String addition) {
        return (existing == null || existing.isBlank())
                ? addition
                : existing + " | " + addition;
    }

    private boolean confirm(String prompt, String keyword) {
        System.out.print(prompt);
        return keyword.equals(s.nextLine().trim());
    }

    private int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);

            try {
                return Integer.parseInt(s.nextLine().trim());
            } catch (NumberFormatException e) {
                System.out.println("Enter a number.");
            }
        }
    }
}
