package gr.tuc.tuclines.service.builder;

import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.SeatCategory;

import java.util.Objects;

/** Τα στοιχεία ενός επιβάτη όπως τα δίνει ο πελάτης ή το πρακτορείο στον BookingBuilder. */
public record PassengerData(String fullName, String idDocument, PassengerCategory category, SeatCategory seatCategory) {

    public PassengerData {
        Objects.requireNonNull(fullName, "fullName is required");
        Objects.requireNonNull(idDocument, "idDocument is required");
        Objects.requireNonNull(category, "category is required");
        Objects.requireNonNull(seatCategory, "seatCategory is required");
    }
}
