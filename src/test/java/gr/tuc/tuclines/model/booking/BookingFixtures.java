package gr.tuc.tuclines.model.booking;

import gr.tuc.tuclines.model.network.NetworkFixtures;
import gr.tuc.tuclines.model.network.Trip;

import java.time.LocalDateTime;

/** Έγκυρες κρατήσεις για τα tests, πάνω στα fixtures του δικτύου. */
public final class BookingFixtures {

    public static final LocalDateTime CREATED = LocalDateTime.of(2027, 7, 1, 10, 0);

    private BookingFixtures() {
    }

    public static Trip anyTrip() {
        return NetworkFixtures.trip(NetworkFixtures.bareRoute("R1"), "T1");
    }

    /** Κράτηση PENDING με λήξη 5 λεπτά μετά τη δημιουργία (reservationHoldMinutes). */
    public static Booking booking(String code) {
        return new Booking(code, anyTrip(), CREATED, CREATED.plusMinutes(5));
    }
}
