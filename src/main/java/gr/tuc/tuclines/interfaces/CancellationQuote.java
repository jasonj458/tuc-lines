package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Αποτέλεσμα ακύρωσης: πόσα επιστρέφονται και πόσα παρακρατούνται.
 *
 * @param bookingCode    ο κωδικός της κράτησης
 * @param refundAmount   το ποσό που επιστρέφεται
 * @param retainedAmount το ποσό που παρακρατείται
 * @param policy         η πολιτική που εφαρμόστηκε, για εμφάνιση στο GUI
 */
public record CancellationQuote(
        String bookingCode,
        BigDecimal refundAmount,
        BigDecimal retainedAmount,
        String policy) {

    public CancellationQuote {
        Objects.requireNonNull(bookingCode, "bookingCode");
        Objects.requireNonNull(refundAmount, "refundAmount");
        Objects.requireNonNull(retainedAmount, "retainedAmount");
        Objects.requireNonNull(policy, "policy");
    }
}
