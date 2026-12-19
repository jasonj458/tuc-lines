package gr.tuc.tuclines.service.builder;

import gr.tuc.tuclines.model.network.VehicleCategory;

import java.util.Objects;

/**
 * Τα στοιχεία ενός οχήματος. Ο οδηγός είναι επιβάτης της ίδιας κράτησης και
 * δηλώνεται με το έγγραφο ταυτότητάς του (driverIdDocument).
 */
public record VehicleData(String licensePlate, VehicleCategory category, String driverIdDocument) {

    public VehicleData {
        PassengerData.requireText(licensePlate, "licensePlate");
        Objects.requireNonNull(category, "category is required");
        PassengerData.requireText(driverIdDocument, "driverIdDocument");
    }
}
