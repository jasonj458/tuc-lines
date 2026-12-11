package gr.tuc.tuclines.interfaces;

import java.util.Objects;

/**
 * Αποτυχία επιχειρηματικής λογικής σε αποθέματα, τιμολόγηση, κρατήσεις ή πληρωμές.
 *
 * <p>Οι υπηρεσίες πετούν checked {@code BookingException} με {@link Reason}, ώστε το
 * GUI να δείχνει συγκεκριμένο μήνυμα χωρίς να διαβάζει κείμενο εξαίρεσης.</p>
 */
public class BookingException extends Exception {

    private static final long serialVersionUID = 1L;

    /** Ο λόγος αποτυχίας μιας ενέργειας κράτησης. */
    public enum Reason {
        INVALID_REQUEST,
        NO_AVAILABILITY,
        SALES_CLOSED,
        HOLD_NOT_FOUND,
        HOLD_EXPIRED,
        BOOKING_NOT_FOUND,
        ALREADY_ISSUED,
        NOT_CANCELLABLE,
        NOT_MODIFIABLE,
        TICKET_NOT_FOUND,
        INVALID_DISCOUNT,
        PRICE_CHANGED,
        GROUP_LIMIT_EXCEEDED,
        PAYMENT_FAILED,
        PAYMENT_UNRESOLVED
    }

    private final Reason reason;

    /**
     * Δημιουργεί αποτυχία με μήνυμα για το χρήστη και λόγο.
     *
     * @param message το μήνυμα που μπορεί να δείξει το GUI
     * @param reason  η κατηγορία της αποτυχίας
     */
    public BookingException(String message, Reason reason) {
        super(message);
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    /**
     * Δημιουργεί αποτυχία με μήνυμα, λόγο και αρχική αιτία.
     *
     * @param message το μήνυμα που μπορεί να δείξει το GUI
     * @param reason  η κατηγορία της αποτυχίας
     * @param cause   η αρχική αιτία
     */
    public BookingException(String message, Reason reason, Throwable cause) {
        super(message, cause);
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    /** Ο λόγος της αποτυχίας, για έλεγχο στο GUI ή στα tests. */
    public Reason reason() {
        return reason;
    }
}
