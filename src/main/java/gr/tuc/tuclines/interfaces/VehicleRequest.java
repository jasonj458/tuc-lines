package gr.tuc.tuclines.interfaces;

import java.util.Objects;

import gr.tuc.tuclines.model.network.VehicleCategory;

/**
 * Όχημα που ζητά θέση στο γκαράζ και οδηγό από τους επιβάτες της ίδιας κράτησης.
 *
 * @param category              η κατηγορία οχήματος
 * @param licensePlate          η πινακίδα κυκλοφορίας
 * @param driverPassengerIndex  η θέση του οδηγού στη λίστα επιβατών (από 0)
 */
public record VehicleRequest(VehicleCategory category, String licensePlate, int driverPassengerIndex) {

    public VehicleRequest {
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(licensePlate, "licensePlate");
        if (licensePlate.isBlank()) {
            throw new IllegalArgumentException("licensePlate must not be blank");
        }
        if (driverPassengerIndex < 0) {
            throw new IllegalArgumentException("driverPassengerIndex must be >= 0");
        }
    }
}
