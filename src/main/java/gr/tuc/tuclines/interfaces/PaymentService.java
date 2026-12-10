package gr.tuc.tuclines.interfaces;

/**
 * Χρέωση και επιστροφή χρημάτων για κρατήσεις.
 */
public interface PaymentService {

    /**
     * Χρεώνει το ποσό του αιτήματος και επιστρέφει απόδειξη.
     *
     * @param request το αίτημα χρέωσης
     * @return η απόδειξη της συναλλαγής, ποτέ {@code null}
     * @throws BookingException αν η πληρωμή αποτύχει
     */
    PaymentReceipt charge(PaymentRequest request) throws BookingException;

    /**
     * Επιστρέφει ποσό για ακύρωση ή αντιλογισμό.
     *
     * @param request το αίτημα επιστροφής
     * @return η απόδειξη της επιστροφής, ποτέ {@code null}
     * @throws BookingException αν η επιστροφή αποτύχει
     */
    RefundReceipt refund(RefundRequest request) throws BookingException;
}
