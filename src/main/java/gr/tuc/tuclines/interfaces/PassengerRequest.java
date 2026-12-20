package gr.tuc.tuclines.interfaces;

import java.time.LocalDate;
import java.util.Objects;

import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.SeatCategory;

/**
 * Στοιχεία επιβάτη για τιμολόγηση και έκδοση εισιτηρίου.
 *
 * @param fullName                το ονοματεπώνυμο
 * @param dateOfBirth             η ημερομηνία γέννησης
 * @param category                η κατηγορία επιβάτη (ενήλικας, παιδί, φοιτητής κ.λπ.)
 * @param seatCategory            η ζητούμενη κατηγορία θέσης ή καμπίνας
 * @param discountDocumentNumber  ο αριθμός δικαιολογητικού έκπτωσης, ή {@code null}
 * @param specialNeeds            ανάγκες προσβασιμότητας, ή {@code null}
 * @param idDocument              αριθμός ταυτότητας ή διαβατηρίου, ή {@code null} για παλιούς καλούντες
 */
public record PassengerRequest(
        String fullName,
        LocalDate dateOfBirth,
        PassengerCategory category,
        SeatCategory seatCategory,
        String discountDocumentNumber,
        String specialNeeds,
        String idDocument) {

    public PassengerRequest {
        Objects.requireNonNull(fullName, "fullName");
        if (fullName.isBlank()) {
            throw new IllegalArgumentException("fullName must not be blank");
        }
        Objects.requireNonNull(dateOfBirth, "dateOfBirth");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(seatCategory, "seatCategory");
    }

    public PassengerRequest(String fullName, LocalDate dateOfBirth, PassengerCategory category,
            SeatCategory seatCategory, String discountDocumentNumber, String specialNeeds) {
        this(fullName, dateOfBirth, category, seatCategory, discountDocumentNumber, specialNeeds, null);
    }
}
