package gr.tuc.tuclines.interfaces;

import java.util.Objects;

/**
 * Κράτηση σε εκκρεμότητα: δεσμευμένες θέσεις και κλειδωμένη τιμή, πριν την πληρωμή.
 *
 * @param bookingCode      ο κωδικός της κράτησης
 * @param customerUsername το όνομα του πελάτη
 * @param hold             η προσωρινή δέσμευση θέσεων
 * @param quote            η κλειδωμένη τιμή
 */
public record PendingBooking(
        String bookingCode,
        String customerUsername,
        Hold hold,
        PriceQuote quote) {

    public PendingBooking {
        Objects.requireNonNull(bookingCode, "bookingCode");
        Objects.requireNonNull(customerUsername, "customerUsername");
        Objects.requireNonNull(hold, "hold");
        Objects.requireNonNull(quote, "quote");
    }
}
