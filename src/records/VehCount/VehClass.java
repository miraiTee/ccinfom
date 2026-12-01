// mago
package records.VehCount;

/***
 * Enum
 * VehClass
 */
public enum VehClass {

    Car("Car", "Passenger cars, taxis, SUVs, and passenger vans used for passenger transport."),
    Motorcycle("Motorcycle", "Two-wheeled motor vehicles."),
    Bus("Bus", "Vehicles classified as buses under the office guide, including minibuses."),
    Jeepney("Jeepney", "Traditional or modern vehicles identified as jeepneys by the office guide."),
    Truck("Truck", "Pickups, cargo vans, and larger goods-carrying vehicles identified under the goods-vehicle definition."),
    Other("Other", "Counted vehicles outside the defined classifications, including vehicles whose class cannot be established.");


    public final String vehicleID;
    public final String description;

    VehClass(String vehicleID, String description) {
        this.vehicleID = vehicleID;
        this.description = description;
    }

    public String getID() {
        return vehicleID;
    }

    public String getDescription() {
        return description;
    }
}