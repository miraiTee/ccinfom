
package records.VehCount;

/**
 * Represents a vehicle classification entry in the VEHCLASSGUIDE table.
 */
public class VehClassGuide {
    // Attributes
    private String vehicleID;
    private String description;
    private boolean isRequired;

    /**
     * Initializes a vehicle classification guide entry.
     *
     * @param vehicleID the vehicle classification label
     * @param description the official classification description
     * @param isRequired whether the classification is required
     */
    public VehClassGuide(String vehicleID, String description, boolean isRequired) {
        this.vehicleID = vehicleID;
        this.description = description;
        this.isRequired = isRequired;
    }

    /**
     * Returns the vehicle classification label.
     *
     * @return the vehicle classification label
     */
    public String getVehicleID() {
        return vehicleID;
    }

    /**
     * Returns the classification description.
     *
     * @return the classification description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Checks whether the classification is required.
     *
     * @return true if required, otherwise false
     */
    public boolean isRequired() {
        return isRequired;
    }
}
