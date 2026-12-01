package records.VehCount;

import records.CountPeriod.PeriodNo;

/**
 * VehCount
 */
public class VehCount {
    private PeriodNo periodNo;
    private VehClass vehClass;
    private int vehicles;
    private String notes;
    private int revNo;

    /**
     * Constructs a VehCount object with the specified values.
     *
     * @param periodNo the counting-period reference
     * @param vehClass the vehicle classification
     * @param vehicles the number of vehicles counted
     * @param notes optional notes about the count
     * @param revNo the record revision number
     */
    public VehCount(String periodNo, String vehClass,
                    int vehicles, String notes, int revNo) {

        this.periodNo = new PeriodNo(periodNo);
        this.vehClass = VehClass.valueOf(vehClass);
        this.vehicles = vehicles;
        this.notes = notes;
        this.revNo = revNo;
    }

    /**
     * Returns the counting-period reference.
     *
     * @return the period reference
     */
    public String getPeriodNo() {
        return periodNo.toString();
    }

    /**
     * Returns the vehicle classification.
     *
     * @return the vehicle classification
     */
    public String getVehClass() {
        return vehClass.name();
    }

    /**
     * Returns the number of vehicles counted.
     *
     * @return the vehicle count
     */
    public int getVehicles() {
        return vehicles;
    }

    /**
     * Returns the optional notes.
     *
     * @return the notes
     */
    public String getNotes() {
        return notes;
    }

    /**
     * Returns the record revision number.
     *
     * @return the revision number
     */
    public int getRevNo() {
        return revNo;
    }

    /**
     * Updates the vehicle count.
     *
     * @param vehicles the new vehicle count
     */
    public void setVehicles(int vehicles) {
        this.vehicles = vehicles;
    }

    /**
     * Updates the optional notes.
     *
     * @param notes the new notes
     */
    public void setNotes(String notes) {
        this.notes = notes;
    }

    /**
     * Updates the record revision number.
     *
     * @param revNo the new revision number
     */
    public void setRevNo(int revNo) {
        this.revNo = revNo;
    }
}
