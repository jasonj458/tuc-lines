package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/**
 * Απόδειξη χρέωσης, όπως την επιστρέφει το {@code PaymentService}.
 *
 * @param transactionId το αναγνωριστικό της συναλλαγής
 * @param bookingCode   ο κωδικός της κράτησης
 * @param amount        το χρεωμένο ποσό
 * @param method        ο τρόπος πληρωμής
 * @param status        η κατάσταση της συναλλαγής
 * @param paidAt        η ώρα καταχώρισης
 */
public record PaymentReceipt(
        String transactionId,
        String bookingCode,
        BigDecimal amount,
        PaymentMethodType method,
        TransactionStatus status,
        LocalDateTime paidAt) {

    public PaymentReceipt {
        Objects.requireNonNull(transactionId, "transactionId");
        Objects.requireNonNull(bookingCode, "bookingCode");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(paidAt, "paidAt");
    }
}
