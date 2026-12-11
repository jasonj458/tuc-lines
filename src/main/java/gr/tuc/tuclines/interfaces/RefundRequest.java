package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Αίτημα επιστροφής χρημάτων για κράτηση.
 *
 * @param bookingCode ο κωδικός της κράτησης
 * @param amount      το ποσό προς επιστροφή σε ευρώ, θετικό
 * @param reason      η αιτία της επιστροφής, για το καθολικό πληρωμών
 */
public record RefundRequest(String bookingCode, BigDecimal amount, String reason) {

    public RefundRequest {
        Objects.requireNonNull(bookingCode, "bookingCode");
        if (bookingCode.isBlank()) {
            throw new IllegalArgumentException("bookingCode must not be blank");
        }
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("expected a positive amount in whole cents");
        }
        Objects.requireNonNull(reason, "reason");
    }
}
