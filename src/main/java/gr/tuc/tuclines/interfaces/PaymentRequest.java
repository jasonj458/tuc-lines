package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.util.Objects;

import gr.tuc.tuclines.model.users.PaymentMethodType;

/**
 * Αίτημα χρέωσης για μια κράτηση.
 *
 * @param bookingCode ο κωδικός της κράτησης
 * @param amount      το ποσό σε ευρώ, θετικό
 * @param method      ο τρόπος πληρωμής (κάρτα ή IRIS)
 */
public record PaymentRequest(String bookingCode, BigDecimal amount, PaymentMethodType method) {

    public PaymentRequest {
        Objects.requireNonNull(bookingCode, "bookingCode");
        if (bookingCode.isBlank()) {
            throw new IllegalArgumentException("bookingCode must not be blank");
        }
        Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("expected a positive amount in whole cents");
        }
        Objects.requireNonNull(method, "method");
    }
}
