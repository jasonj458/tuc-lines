package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Αποτέλεσμα επεξεργασίας ενός αιτήματος πρακτορείου, όπως το δέχεται το
 * {@code POST /agency-service/results}.
 *
 * @param requestId     το αναγνωριστικό του αιτήματος
 * @param status        {@link Status#ACCEPTED} ή {@link Status#REJECTED}
 * @param reason        ο λόγος απόρριψης· υποχρεωτικός όταν το status είναι {@code REJECTED}
 * @param processedAt   η (προσομοιωμένη) ώρα επεξεργασίας ή {@code null}
 * @param bookingCode   ο κωδικός κράτησης που δημιουργήθηκε ή {@code null}
 * @param netAmount     το ποσό χρέωσης/πίστωσης του wallet ή {@code null}
 * @param walletBalance η οφειλή του πρακτορείου μετά την κίνηση ή {@code null}
 * @param assignments   οι θέσεις που δόθηκαν· κενή λίστα αν δεν υπάρχουν
 */
public record AgencyRequestResult(
        String requestId,
        Status status,
        String reason,
        LocalDateTime processedAt,
        String bookingCode,
        BigDecimal netAmount,
        BigDecimal walletBalance,
        List<SeatAssignment> assignments) {

    /** Η κατάσταση που δέχεται το Agency Service. */
    public enum Status {
        ACCEPTED,
        REJECTED
    }

    public AgencyRequestResult {
        Objects.requireNonNull(requestId, "requestId");
        if (requestId.isBlank()) {
            throw new IllegalArgumentException("requestId must not be blank");
        }
        Objects.requireNonNull(status, "status");
        if (status == Status.REJECTED && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("Το reason είναι υποχρεωτικό όταν status = REJECTED");
        }
        assignments = assignments == null ? List.of() : List.copyOf(assignments);
    }

    /**
     * Αποδεκτό αποτέλεσμα χωρίς θέσεις (π.χ. SETTLEMENT ή CANCEL).
     *
     * @param requestId     το αναγνωριστικό του αιτήματος
     * @param bookingCode   ο κωδικός κράτησης
     * @param netAmount     το ποσό χρέωσης/πίστωσης του wallet
     * @param walletBalance η οφειλή του πρακτορείου μετά την κίνηση
     * @param processedAt   η ώρα επεξεργασίας
     * @return το αποτέλεσμα
     */
    public static AgencyRequestResult accepted(String requestId, String bookingCode, BigDecimal netAmount,
            BigDecimal walletBalance, LocalDateTime processedAt) {
        return accepted(requestId, bookingCode, netAmount, walletBalance, processedAt, List.of());
    }

    /**
     * Αποδεκτό αποτέλεσμα με τις θέσεις που δόθηκαν (RESERVE, ISSUE).
     *
     * @param requestId     το αναγνωριστικό του αιτήματος
     * @param bookingCode   ο κωδικός κράτησης
     * @param netAmount     το ποσό χρέωσης/πίστωσης του wallet
     * @param walletBalance η οφειλή του πρακτορείου μετά την κίνηση
     * @param processedAt   η ώρα επεξεργασίας
     * @param assignments   οι θέσεις
     * @return το αποτέλεσμα
     */
    public static AgencyRequestResult accepted(String requestId, String bookingCode, BigDecimal netAmount,
            BigDecimal walletBalance, LocalDateTime processedAt, List<SeatAssignment> assignments) {
        return new AgencyRequestResult(requestId, Status.ACCEPTED, null, processedAt, bookingCode, netAmount,
                walletBalance, assignments);
    }

    /**
     * Απορριπτέο αποτέλεσμα.
     *
     * @param requestId   το αναγνωριστικό του αιτήματος
     * @param reason      ο λόγος απόρριψης
     * @param processedAt η ώρα επεξεργασίας
     * @return το αποτέλεσμα
     */
    public static AgencyRequestResult rejected(String requestId, String reason, LocalDateTime processedAt) {
        return new AgencyRequestResult(requestId, Status.REJECTED, reason, processedAt, null, null, null, List.of());
    }
}
