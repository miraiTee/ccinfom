package records.Point;

/** One saved monitoring point, exactly as loaded from the database (brgyname comes from the barangay table). */
public record MonitoringPoint(String pointNo, String name, String brgyCode, String brgyName,
                              String landmark, String coverage, int active, int revNo) {
}
