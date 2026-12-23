package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.TransactionType;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/**
 * Χρέωση και επιστροφή χρημάτων για κρατήσεις.
 * PAYMENT_FAILED σημαίνει οριστική απόρριψη. Για άγνωστη έκβαση ή εκκρεμή
 * συναλλαγή χρησιμοποιείται PAYMENT_UNRESOLVED και δεν γίνεται αυτόματη επανάληψη.
 */
public interface PaymentService {

    default void restore(Booking booking, PaymentMethodType method) { }

    default String origin(PaymentMethodType method) {
        return null;
    }

    /**
     * Χρεώνει το ποσό του αιτήματος και επιστρέφει απόδειξη.
     *
     * @param request το αίτημα χρέωσης
     * @return η απόδειξη της συναλλαγής, ποτέ {@code null}
     * @throws BookingException αν η πληρωμή αποτύχει
     */
    default PaymentReceipt charge(PaymentRequest request) throws BookingException {
        return charge(request, UUID.randomUUID());
    }

    /**
     * Επιστρέφει ποσό για ακύρωση ή αντιλογισμό.
     *
     * @param request το αίτημα επιστροφής
     * @return η απόδειξη της επιστροφής, ποτέ {@code null}
     * @throws BookingException αν η επιστροφή αποτύχει
     */
    default RefundReceipt refund(RefundRequest request) throws BookingException {
        return refund(request, UUID.randomUUID());
    }

    /**
     * Χρεώνει με αναγνωριστικό που πρέπει να διατηρηθεί για έλεγχο από τον πάροχο.
     * Επανάληψη του ίδιου αιτήματος με το ίδιο ID δεν δημιουργεί νέα συναλλαγή.
     */
    PaymentReceipt charge(PaymentRequest request, UUID attemptId) throws BookingException;

    /** Ισχύει η ίδια συμπεριφορά επανάληψης και για επιστροφές. */
    RefundReceipt refund(RefundRequest request, UUID attemptId) throws BookingException;

    /**
     * Επιστρέφει true μόνο αν ο πάροχος επιβεβαίωσε οριστική απόρριψη ή πλήρη
     * αντιλογισμό της συγκεκριμένης προσπάθειας. Άγνωστη ή εκκρεμής εγγραφή
     * παραμένει false. Η υλοποίηση χρησιμοποιεί το ID που παρέλαβε στην αρχική κλήση.
     *
     * @param attemptId το αναγνωριστικό της προσπάθειας χρέωσης ή επιστροφής
     * @return true αν η προσπάθεια δεν μετέφερε χρήματα
     * @throws BookingException αν ο πάροχος δεν απαντήσει
     */
    boolean hasNoPaymentEffect(UUID attemptId) throws BookingException;

    default boolean supportsChargeLookup() {
        return false;
    }

    /** Αναζητά την αρχική χρέωση με το αναγνωριστικό της, χωρίς νέα χρέωση. */
    default Optional<PaymentReceipt> findCharge(PaymentRequest request, UUID attemptId) throws BookingException {
        return Optional.empty();
    }

    /** Αντιλογίζει τη συγκεκριμένη χρέωση με σταθερό αναγνωριστικό επανάληψης. */
    default RefundReceipt reverseRecoveredCharge(PaymentRequest request, PaymentReceipt capture, UUID reversalId)
            throws BookingException {
        return refund(new RefundRequest(request.bookingCode(), capture.amount(), "Αντιλογισμός εκπρόθεσμης πληρωμής"),
                reversalId);
    }

    default boolean hasNoPaymentEffect(UUID attemptId, TransactionType type, PaymentMethodType method,
            BigDecimal amount) throws BookingException {
        return hasNoPaymentEffect(attemptId);
    }

    default boolean hasNoRefundEffect(Booking booking, UUID attemptId, PaymentMethodType method, BigDecimal amount)
            throws BookingException {
        return hasNoPaymentEffect(attemptId, TransactionType.REFUND, method, amount);
    }
}
