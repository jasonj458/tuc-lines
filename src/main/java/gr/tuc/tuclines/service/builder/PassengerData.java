package gr.tuc.tuclines.service.builder;

import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.SeatCategory;

import java.util.Objects;

/**
 * Τα στοιχεία ενός επιβάτη όπως τα δίνει ο πελάτης ή το πρακτορείο στον BookingBuilder.
 *
 * @param discountDocumentNumber αριθμός εγγράφου έκπτωσης (φοιτητής, ΑμεΑ κ.λπ.), ή null
 * @param specialNeeds           ειδικές ανάγκες, ή null
 */
public record PassengerData(String fullName, String idDocument, PassengerCategory category, SeatCategory seatCategory,
        String discountDocumentNumber, String specialNeeds) {

    public PassengerData {
        requireText(fullName, "fullName");
        requireText(idDocument, "idDocument");
        Objects.requireNonNull(category, "category is required");
        Objects.requireNonNull(seatCategory, "seatCategory is required");
    }

    /** Επιβάτης χωρίς έγγραφο έκπτωσης και ειδικές ανάγκες. */
    public PassengerData(String fullName, String idDocument, PassengerCategory category, SeatCategory seatCategory) {
        this(fullName, idDocument, category, seatCategory, null, null);
    }

    /** Υποχρεωτικό κείμενο: ούτε null ούτε κενό. */
    static void requireText(String value, String field) {
        Objects.requireNonNull(value, field + " is required");
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
