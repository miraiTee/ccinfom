package records.CountPeriod.crud;

import app.Session;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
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
import records.CountPeriod.PeriodNo;
import records.CountPeriod.Status;
import records.CountPeriod.crud.PeriodLock.Rejected;


public class UpdatePeriods {
    private static final int MAX_NOTES = 255;
    private static final Duration PERIOD_LENGTH = PeriodRules.PERIOD_LENGTH;

    private static final String SELECT_COLS =
            "SELECT periodno, pointno, directn, startat, endat, "
                    + "method, devno, status, notes, revno FROM countperiod ";

    private final Connection conn;
    private final Scanner s;
    private final BooleanSupplier correctionAuthorized;

    // Reopening a completed period is a supervisor-only correction.
    public UpdatePeriods(Connection conn, Scanner s) {
        this(conn, s, Session::isSupervisor);
    }

    public UpdatePeriods(Connection conn, Scanner s, BooleanSupplier correctionAuthorized) {
        this.conn = conn;
        this.s = s;
        this.correctionAuthorized = correctionAuthorized;
    }

    private void inTransaction(PeriodLock.SqlAction action) throws SQLException {
        PeriodLock.inTransaction(conn, action);
    }

    public void run() {
        while (true) {
            System.out.println("\nPeriod management");
            System.out.println("[1] View and manage drafts");
            if (correctionAuthorized.getAsBoolean()) {
                System.out.println("[2] Reopen a completed period for correction");
            }
            System.out.println("[0] Exit");

            try {
                int choice = readInt("Choose an option: ");
                switch (choice) {
                    case 1 -> manageDrafts();
                    case 2 -> reopenCompletedPeriod();
                    case 0 -> {
                        return;
                    }
                    default -> System.out.println("Invalid selection.");
                }
            } catch (NoSuchElementException e) {
                System.out.println("No more input; leaving period management.");
                return;
            } catch (SQLException | IllegalArgumentException | Rejected e) {
                System.out.println("Could not complete operation: " + e.getMessage());
            }
        }
    }


    // ---------------------------------------------------------------- drafts

    private void manageDrafts() throws SQLException {
        List<CountPeriod> drafts = getPeriodsByStatus(Status.Draft);

        if (drafts.isEmpty()) {
            System.out.println("There are no draft periods.");
            return;
        }

        System.out.println("\nDraft periods:");
        for (int i = 0; i < drafts.size(); i++) {
            CountPeriod p = drafts.get(i);
            System.out.printf("[%d] %s | %s | %s | Revision %d%n",
                    i + 1, p.getPeriodNo(), p.getPointNo(), p.getStartAt(), p.getRevNo());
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
        int seenRevNo = chosen.getRevNo();   // what the operator is looking at

        System.out.println("\nSelected period:");
        displayPeriod(chosen);
        System.out.println("[1] Edit method/device");
        System.out.println("[2] Lock in as Completed");
        System.out.println("[0] Leave as Draft");

        switch (readInt("Choose an action: ")) {
            case 1 -> editDraft(periodNo, seenRevNo);
            case 2 -> lockInDraft(periodNo, seenRevNo);
            case 0 -> System.out.println("Period left as Draft.");
            default -> System.out.println("Invalid selection; period left unchanged.");
        }
    }

    private void editDraft(String periodNo, int seenRevNo) throws SQLException {
        // Ask everything first, without holding a lock.
        CountPeriod current = getPeriod(periodNo);

        if (!isStillDraftAtRevision(current, seenRevNo)) {
            return;
        }
        if (!endMatchesStart(current)) {
            System.out.println("This period's end is not exactly 15 minutes after its start; "
                    + "fix the data before editing.");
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

        if (newMethod == current.getMethod() && Objects.equals(newDeviceNo, current.getDevNo())) {
            System.out.println("No changes to save.");
            return;
        }

        String newNotes = current.getNotes();
        if (!Objects.equals(newDeviceNo, current.getDevNo())) {
            System.out.print("Note explaining the device change ("
                    + (current.getDevNo() == null ? "-" : current.getDevNo()) + " -> "
                    + (newDeviceNo == null ? "-" : newDeviceNo) + "): ");
            String note = s.nextLine().trim();
            if (note.isEmpty()) {
                System.out.println("A note is required when the device changes.");
                return;
            }

            newNotes = appendNote(current.getNotes(), note);
            if (newNotes.length() > MAX_NOTES) {
                System.out.println("Existing notes plus this note exceed " + MAX_NOTES
                        + " characters. Shorten the note.");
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

        // Then lock, re-check everything, and write.
        inTransaction(() -> {
            CountPeriod period = getAndLockPeriod(periodNo);
            requireDraftAtRevision(period, seenRevNo);

            if (!endMatchesStart(period)) {
                throw new Rejected("This period's end is not exactly 15 minutes after its start; "
                        + "fix the data before editing.");
            }
            if (deviceToSave != null && !PeriodRules.isDeviceEligible(
                    conn, deviceToSave, period.getStartAt(), periodNo, true)) {
                throw new Rejected("That device is no longer eligible (inactive or already assigned "
                        + "to an overlapping period). Try again.");
            }

            String sql = """
                    UPDATE countperiod
                    SET method = ?, devno = ?, notes = ?, revno = revno + 1
                    WHERE periodno = ? AND status = ? AND revno = ?
                    """;
            int updated;
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, methodToSave.name());
                stmt.setString(2, deviceToSave);
                stmt.setString(3, notesToSave);
                stmt.setString(4, periodNo);
                stmt.setString(5, Status.Draft.name());
                stmt.setInt(6, seenRevNo);
                updated = stmt.executeUpdate();
            }
            if (updated != 1) {
                throw new Rejected("Period was changed by someone else. Reload and try again.");
            }
        });
        System.out.println("Draft updated; revision number increased.");
    }

    private void lockInDraft(String periodNo, int seenRevNo) throws SQLException {
        // Preview the checks first (read-only, no lock) so the operator isn't asked
        // to confirm something that will fail.
        CountPeriod current = getPeriod(periodNo);

        if (!isStillDraftAtRevision(current, seenRevNo)) {
            return;
        }
        periodReadyToComplete(current, false);
        countsAreCompleteAndValid(periodNo, false);

        if (!confirm("Lock this period in as Completed? Type LOCK to confirm: ", "LOCK")) {
            System.out.println("Period left as Draft.");
            return;
        }

        // Parent first, then children: same order as every count write.
        inTransaction(() -> {
            CountPeriod period = getAndLockPeriod(periodNo);
            requireDraftAtRevision(period, seenRevNo);
            periodReadyToComplete(period, true);
            countsAreCompleteAndValid(periodNo, true);

            String sql = """
                    UPDATE countperiod
                    SET status = ?, revno = revno + 1
                    WHERE periodno = ? AND status = ? AND revno = ?
                    """;
            int updated;
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, Status.Completed.name());
                stmt.setString(2, periodNo);
                stmt.setString(3, Status.Draft.name());
                stmt.setInt(4, seenRevNo);
                updated = stmt.executeUpdate();
            }
            if (updated != 1) {
                throw new Rejected("Period was changed by someone else. Reload and try again.");
            }
        });
        System.out.println("Period locked in as Completed.");
    }

    private static void requireDraftAtRevision(CountPeriod period, int seenRevNo) {
        if (period == null || period.getStatus() != Status.Draft) {
            throw new Rejected("The period is no longer a Draft.");
        }
        if (period.getRevNo() != seenRevNo) {
            throw new Rejected("The period was changed by someone else. Reload and try again.");
        }
    }

    private void reopenCompletedPeriod() throws SQLException {
        if (!correctionAuthorized.getAsBoolean()) {
            System.out.println("Reopening a completed period needs a supervisor account.");
            return;
        }

        System.out.print("Enter the completed period reference to correct: ");
        String input = s.nextLine().trim().toUpperCase();
        if (input.isEmpty()) {
            System.out.println("Period reference cannot be empty.");
            return;
        }
        String periodNo = new PeriodNo(input).toString();

        CountPeriod seen = getPeriod(periodNo);
        if (seen == null || seen.getStatus() != Status.Completed) {
            System.out.println("Completed period not found.");
            return;
        }
        displayPeriod(seen);

        System.out.print("Authorised by (name or ID): ");
        String who = s.nextLine().trim();
        if (who.isEmpty()) {
            System.out.println("Who authorised this correction is required.");
            return;
        }

        System.out.print("Enter the reason for this correction: ");
        String reason = s.nextLine().trim();
        if (reason.isEmpty()) {
            System.out.println("A reason is required.");
            return;
        }

        String newNotes = appendNote(seen.getNotes(), "Correction by " + who + ": " + reason);
        int seenRevNo = seen.getRevNo();

        System.out.println("This will reopen the period as Draft; it must be re-completed.");
        if (!confirm("Type REOPEN to confirm: ", "REOPEN")) {
            System.out.println("Correction cancelled.");
            return;
        }

        inTransaction(() -> {
            CountPeriod period = getAndLockPeriod(periodNo);

            if (period == null || period.getStatus() != Status.Completed
                    || period.getRevNo() != seenRevNo) {
                throw new Rejected("Completed period not found or changed by someone else. "
                        + "Reload and try again.");
            }

            if (newNotes.length() > MAX_NOTES) {
                throw new Rejected("Existing notes plus this reason exceed " + MAX_NOTES
                        + " characters. Shorten the reason.");
            }

            String sql = """
                    UPDATE countperiod
                    SET notes = ?, status = ?, revno = revno + 1
                    WHERE periodno = ? AND status = ? AND revno = ?
                    """;
            int updated;
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, newNotes);
                stmt.setString(2, Status.Draft.name());
                stmt.setString(3, periodNo);
                stmt.setString(4, Status.Completed.name());
                stmt.setInt(5, seenRevNo);
                updated = stmt.executeUpdate();
            }
            if (updated != 1) {
                throw new Rejected("Correction was not applied.");
            }
        });
        System.out.println("Period reopened as Draft; reason appended to notes. "
                + "Use \"View and manage drafts\" to correct it.");
    }


    private boolean isStillDraftAtRevision(CountPeriod period, int seenRevNo) {
        if (period == null || period.getStatus() != Status.Draft) {
            System.out.println("The period is no longer a Draft.");
            return false;
        }
        if (period.getRevNo() != seenRevNo) {
            System.out.println("The period was changed by someone else. Reload and try again.");
            return false;
        }
        return true;
    }

    private boolean endMatchesStart(CountPeriod p) {
        return Duration.between(p.getStartAt(), p.getEndAt()).equals(PERIOD_LENGTH);
    }

    // Everything about the period itself that must hold before it can be Completed.
    // lock = true when called inside the completion transaction.
    private void periodReadyToComplete(CountPeriod p, boolean lock) throws SQLException {
        if (!endMatchesStart(p)) {
            throw new Rejected("Cannot complete: end must be exactly 15 minutes after start.");
        }

        if (p.getEndAt().isAfter(PeriodRules.now(conn))) {
            throw new Rejected("Cannot complete: this interval has not finished yet.");
        }

        if (p.getMethod() == Method.Device) {
            if (p.getDevNo() == null) {
                throw new Rejected("Cannot complete: the Device method requires a device.");
            }
            // Not checked for "active": the device may have been retired since this was drafted
            if (!PeriodRules.isDeviceValidForCompletion(conn, p.getDevNo(), p.getStartAt(),
                    p.getPeriodNo().toString(), lock)) {
                throw new Rejected("Cannot complete: device " + p.getDevNo()
                        + " overlaps another period.");
            }
        } else if (p.getDevNo() != null) {
            throw new Rejected("Cannot complete: a Manual period must not have a device.");
        }
    }

    // lock = true only inside the completion transaction (after the parent row is locked).
    // The preview runs in autocommit, where FOR UPDATE would release instantly, so it only reads.
    private void countsAreCompleteAndValid(String periodNo, boolean lock) throws SQLException {
        List<String> required = PeriodRules.requiredClasses(conn);
        Map<String, Long> counts = new HashMap<>();

        String sql = "SELECT vehclass, vehicles FROM vehcount WHERE periodno = ?"
                + (lock ? " FOR UPDATE" : "");
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, periodNo);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    long v = rs.getLong("vehicles");   // unsigned column: can exceed int range
                    counts.put(rs.getString("vehclass"), rs.wasNull() ? null : v);
                }
            }
        }

        List<String> missing = new ArrayList<>();
        List<String> invalid = new ArrayList<>();
        for (String cls : required) {
            if (!counts.containsKey(cls)) {
                missing.add(cls);
            } else if (counts.get(cls) == null || counts.get(cls) < 0) {
                invalid.add(cls);
            }
        }

        if (!missing.isEmpty()) {
            throw new Rejected("Cannot complete: " + (required.size() - missing.size()) + " of "
                    + required.size() + " vehicle categories recorded. Missing: " + missing);
        }
        if (!invalid.isEmpty()) {
            throw new Rejected("Cannot complete: blank or negative counts for " + invalid);
        }
    }


    private List<CountPeriod> getPeriodsByStatus(Status status) throws SQLException {
        List<CountPeriod> periods = new ArrayList<>();
        String sql = SELECT_COLS + "WHERE status = ? ORDER BY startat";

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

    private CountPeriod getPeriod(String periodNo) throws SQLException {
        String sql = SELECT_COLS + "WHERE periodno = ?";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, periodNo);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? readPeriod(rs) : null;
            }
        }
    }

    // Must be called inside inTransaction, or the lock is released immediately.
    private CountPeriod getAndLockPeriod(String periodNo) throws SQLException {
        String sql = SELECT_COLS + "WHERE periodno = ? FOR UPDATE";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, periodNo);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? readPeriod(rs) : null;
            }
        }
    }

    private CountPeriod readPeriod(ResultSet rs) throws SQLException {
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

    private LocalDateTime toDateTime(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        if (ts == null) {
            throw new SQLException("Period " + rs.getString("periodno") + " has no "
                    + column + " value.");
        }
        return ts.toLocalDateTime();
    }

    private Method chooseMethod() {
        Method[] methods = Method.values();

        while (true) {
            System.out.println("Select counting method:");
            for (int i = 0; i < methods.length; i++) {
                System.out.println("[" + (i + 1) + "] " + methods[i]);
            }
            int choice = readInt("Enter choice: ");
            if (choice >= 1 && choice <= methods.length) {
                return methods[choice - 1];
            }
            System.out.println("Invalid method selection.");
        }
    }

    private String chooseEligibleDevice(CountPeriod period) throws SQLException {
        List<String[]> eligible = PeriodRules.eligibleDevices(
                conn, period.getStartAt(), period.getPeriodNo().toString());

        if (eligible.isEmpty()) {
            System.out.println("No eligible devices are available for this interval.");
            return null;
        }

        while (true) {
            System.out.println("Select device (0 to cancel):");
            for (int i = 0; i < eligible.size(); i++) {
                System.out.println("[" + (i + 1) + "] " + eligible.get(i)[1]);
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
        System.out.println("Device: " + (p.getDevNo() == null ? "-" : p.getDevNo()));
        System.out.println("Status: " + p.getStatus());
        System.out.println("Revision: " + p.getRevNo());
        System.out.println("Notes: " + (p.getNotes() == null ? "-" : p.getNotes()));
    }

    private String appendNote(String existing, String addition) {
        return (existing == null || existing.isBlank()) ? addition : existing + " | " + addition;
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