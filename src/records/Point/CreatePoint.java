package records.Point;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Scanner;
import java.util.Set;

/** Create a monitoring point: search first, then a validated form, then one transaction. */
public class CreatePoint {
    // Length rules: the maximums are the column sizes; the minimums are this module's "meaningful text" rule.
    static final int REF_MAX = 12;
    static final int NAME_MIN = 3, NAME_MAX = 100;
    static final int LANDMARK_MIN = 3, LANDMARK_MAX = 180;
    static final int COVERAGE_MIN = 15, COVERAGE_MAX = 255;

    private final Connection conn;
    private final Scanner s;

    public CreatePoint(Connection conn, Scanner s) {
        this.conn = conn;
        this.s = s;
    }

    public void run() throws SQLException {
        List<String[]> barangays = PointDao.barangays(conn);
        if (barangays.isEmpty()) {
            System.out.println("No barangays are registered, so a point cannot be created.");
            System.out.println("Add one first under Barangay Register.");
            return;
        }

        // Step 1: the operator must look for an existing point before creating a new one.
        System.out.println("\nStep 1: search existing points before creating a new one.");
        PointSearch search = new PointSearch(conn, s);
        while (search.searchesRun() == 0) {
            search.run(false);
            if (search.searchesRun() == 0 && !PointInput.yes(s, "You must run at least one search first. Try again?")) {
                System.out.println("Creation cancelled.");
                return;
            }
        }
        if (!PointInput.yes(s, "Nothing above is the point you need. Continue to create a new point?")) {
            System.out.println("Creation cancelled.");
            return;
        }

        // Step 2: the form.
        System.out.println("\nStep 2: new point details.");
        String pointNo = askPointNo();
        if (pointNo == null) {
            cancelled();
            return;
        }
        String name = PointInput.ask(s, "Point name", NAME_MIN, NAME_MAX);
        if (name == null) {
            cancelled();
            return;
        }
        String brgyCode = PointInput.chooseBarangay(s, barangays, null);
        if (brgyCode == null) {
            cancelled();
            return;
        }
        String landmark = PointInput.ask(s, "Landmark", LANDMARK_MIN, LANDMARK_MAX);
        if (landmark == null) {
            cancelled();
            return;
        }
        System.out.println("\nCoverage must state the counting boundary, the carriageway/lanes counted, and exclusions.");
        String coverage = PointInput.ask(s, "Coverage", COVERAGE_MIN, COVERAGE_MAX);
        if (coverage == null) {
            cancelled();
            return;
        }

        // Similar existing points need a human decision; nothing is merged automatically.
        List<String> similar = findSimilar(name, brgyCode, landmark, coverage);
        if (!similar.isEmpty()) {
            System.out.println("\nThese existing points look similar. Please inspect them (Search > open) before continuing:");
            similar.forEach(line -> System.out.println("  " + line));
            if (!PointInput.confirm(s, "Type YES to create this as a separate point, anything else to cancel: ", "YES")) {
                System.out.println("Creation cancelled. Nothing was merged or changed.");
                return;
            }
        }

        String brgyName = barangays.stream().filter(b -> b[0].equals(brgyCode)).findFirst().get()[1];
        System.out.println("\nPlease check the new point:");
        System.out.println("Reference : " + pointNo);
        System.out.println("Name      : " + name);
        System.out.println("Barangay  : " + brgyCode + " - " + brgyName);
        System.out.println("Landmark  : " + landmark);
        System.out.println("Coverage  : " + coverage);
        System.out.println("Active    : 1 (new points start active), Revision: 1");
        if (!PointInput.confirm(s, "Type SAVE to confirm: ", "SAVE")) {
            System.out.println("Creation cancelled.");
            return;
        }
        save(pointNo, name, brgyCode, landmark, coverage);
    }

    private void cancelled() {
        System.out.println("Creation cancelled.");
    }

    /** Office-issued reference typed by the operator: letters, digits, hyphen; must not exist yet. */
    private String askPointNo() throws SQLException {
        while (true) {
            System.out.print("Point reference, office-issued, up to " + REF_MAX + " characters (/cancel to abort): ");
            String v = PointInput.clean(s.nextLine());
            if (v.equalsIgnoreCase(PointInput.CANCEL)) {
                return null;
            }
            if (!v.matches("[A-Za-z0-9-]{1," + REF_MAX + "}")) {
                System.out.println("Use 1-" + REF_MAX + " letters, digits or hyphens, with no spaces.");
                continue;
            }
            String ref = v.toUpperCase();
            MonitoringPoint existing = PointDao.find(conn, ref);
            if (existing != null) {
                System.out.println("Reference " + ref + " is already used by \"" + existing.name()
                        + "\". Pick another, or cancel and open the existing point.");
                continue;
            }
            return ref;
        }
    }

    private static String normalise(String text) {
        return text.toLowerCase().replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    private static Set<String> tokens(String normalised) {
        Set<String> out = new HashSet<>();
        for (String t : normalised.split(" ")) {
            if (t.length() >= 3) {
                out.add(t);
            }
        }
        return out;
    }

    /** Names that are equal, contain one another, or share two or more words; same barangay+landmark; same coverage. */
    private List<String> findSimilar(String name, String brgyCode, String landmark, String coverage)
            throws SQLException {
        List<String> hits = new ArrayList<>();
        String n = normalise(name);
        Set<String> nTokens = tokens(n);

        for (MonitoringPoint p : PointDao.all(conn)) {
            String pn = normalise(p.name());
            Set<String> shared = new HashSet<>(tokens(pn));
            shared.retainAll(nTokens);

            String why = null;
            if (pn.equals(n)) {
                why = "same name";
            } else if (!pn.isEmpty() && (pn.contains(n) || n.contains(pn))) {
                why = "name contains/is contained in the new name";
            } else if (shared.size() >= 2) {
                why = "shares words " + shared;
            } else if (p.brgyCode().equals(brgyCode) && normalise(p.landmark()).equals(normalise(landmark))) {
                why = "same barangay and landmark";
            } else if (normalise(p.coverage()).equals(normalise(coverage))) {
                why = "same coverage text";
            }
            if (why != null) {
                hits.add(p.pointNo() + " | " + p.name() + " | " + p.brgyCode() + " | active=" + p.active()
                        + "   <- " + why);
            }
        }
        return hits;
    }

    private void save(String pointNo, String name, String brgyCode, String landmark, String coverage) {
        boolean original = true;
        try {
            original = conn.getAutoCommit();
            conn.setAutoCommit(false);

            String sql = "INSERT INTO point (pointno, pointnam, brgycode, landmark, coverage, active, revno) "
                    + "VALUES (?, ?, ?, ?, ?, 1, 1)";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, pointNo);
                stmt.setString(2, name);
                stmt.setString(3, brgyCode);
                stmt.setString(4, landmark);
                stmt.setString(5, coverage);
                stmt.executeUpdate();
            }
            conn.commit();
            System.out.println("\nMonitoring point " + pointNo + " created (active = 1, revision 1).");
        } catch (SQLException e) {
            PointDao.rollbackQuietly(conn);
            if (e.getErrorCode() == PointDao.ERR_DUPLICATE) {
                System.out.println("Not saved: reference " + pointNo + " was taken by someone else a moment ago.");
            } else if (e.getErrorCode() == PointDao.ERR_PARENT_MISSING) {
                System.out.println("Not saved: barangay " + brgyCode + " no longer exists in the barangay register.");
            } else {
                System.out.println("Not saved: " + e.getMessage());
            }
        } finally {
            PointDao.restoreAutoCommit(conn, original);
        }
    }
}
