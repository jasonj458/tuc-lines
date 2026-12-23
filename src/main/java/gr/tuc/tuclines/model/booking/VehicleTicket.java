package gr.tuc.tuclines.model.booking;

import gr.tuc.tuclines.model.network.VehicleCategory;

import java.util.Objects;

/** Εισιτήριο οχήματος (Σχ. 8.3). Κάθε όχημα έχει υποχρεωτικά οδηγό. */
public class VehicleTicket extends Ticket {

    private final String licensePlate;
    private final VehicleCategory vehicleCategory;

    // VehicleTicket 0..1 -- 1 PassengerTicket «driven by»
    private final PassengerTicket driver;

    public VehicleTicket(String ticketNumber, String licensePlate, VehicleCategory vehicleCategory,
            PassengerTicket driver) {
        super(ticketNumber);
        this.licensePlate = Objects.requireNonNull(licensePlate, "licensePlate is required");
        this.vehicleCategory = Objects.requireNonNull(vehicleCategory, "vehicleCategory is required");
        this.driver = Objects.requireNonNull(driver, "driver is required");
    }

    /** Το όχημα ταξιδεύει μόνο αν είναι παρών και ο οδηγός του. */
    @Override
    public boolean isPresent() {
        return super.isPresent() && driver.isPresent();
    }

    public String getLicensePlate() { return licensePlate; }
    public VehicleCategory getVehicleCategory() { return vehicleCategory; }
    public PassengerTicket getDriver() { return driver; }
}
