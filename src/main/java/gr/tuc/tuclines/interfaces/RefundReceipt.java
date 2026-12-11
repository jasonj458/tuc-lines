package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import gr.tuc.tuclines.model.booking.TransactionStatus;

/**
 * Απόδειξη επιστροφής χρημάτων.
 *
 * @param transactionId το αναγνωριστικό της αντίστροφης συναλλαγής
 * @param bookingCode   ο κωδικός της κράτησης
 * @param amount        το επιστρεφόμενο ποσό
 * @param status        η κατάσταση της συναλλαγής
 * @param refundedAt    η ώρα καταχώρισης
 */
public record RefundReceipt(
        String transactionId,
        String bookingCode,
        BigDecimal amount,
        TransactionStatus status,
        LocalDateTime refundedAt) {

    public RefundReceipt {
        Objects.requireNonNull(transactionId, "transactionId");
        Objects.requireNonNull(bookingCode, "bookingCode");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(refundedAt, "refundedAt");
    }
}
