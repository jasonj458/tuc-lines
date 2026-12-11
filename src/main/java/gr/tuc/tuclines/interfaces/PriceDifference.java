package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.util.Objects;

import gr.tuc.tuclines.model.network.SeatCategory;

/**
 * Διαφορά τιμής για αλλαγή κατηγορίας θέσης.
 *
 * <p>Θετικό {@code amountDue} σημαίνει επιπλέον χρέωση· αρνητικό σημαίνει επιστροφή.</p>
 *
 * @param bookingCode      ο κωδικός της κράτησης
 * @param ticketNumber     ο αριθμός του εισιτηρίου
 * @param requestedCategory η ζητούμενη κατηγορία θέσης
 * @param amountDue        η υπογεγραμμένη διαφορά σε ευρώ
 */
public record PriceDifference(
        String bookingCode,
        String ticketNumber,
        SeatCategory requestedCategory,
        BigDecimal amountDue) {

    public PriceDifference {
        Objects.requireNonNull(bookingCode, "bookingCode");
        Objects.requireNonNull(ticketNumber, "ticketNumber");
        Objects.requireNonNull(requestedCategory, "requestedCategory");
        Objects.requireNonNull(amountDue, "amountDue");
    }

    /** {@code true} όταν η αλλαγή απαιτεί πρόσθετη πληρωμή. */
    public boolean requiresPayment() {
        return amountDue.signum() > 0;
    }

    /** {@code true} όταν η αλλαγή επιστρέφει χρήματα στον πελάτη. */
    public boolean requiresRefund() {
        return amountDue.signum() < 0;
    }
}
