package gr.tuc.tuclines.service.builder;

import gr.tuc.tuclines.model.network.VehicleCategory;

import java.util.Objects;

/**
 * Τα στοιχεία ενός οχήματος. Ο οδηγός είναι επιβάτης της ίδιας κράτησης και
 * δηλώνεται με το έγγραφο ταυτότητάς του (driverIdDocument).
 */
public record VehicleData(String licensePlate, VehicleCategory category, String driverIdDocument) {

    public VehicleData {
        Objects.requireNonNull(licensePlate, "licensePlate is required");
        Objects.requireNonNull(category, "category is required");
        Objects.requireNonNull(driverIdDocument, "driverIdDocument is required");
    }
}
