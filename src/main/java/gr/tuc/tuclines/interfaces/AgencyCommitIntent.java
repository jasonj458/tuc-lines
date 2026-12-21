package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import gr.tuc.tuclines.model.users.AgencyRequestDetails;

/**
 * Write-ahead πρόθεση οικονομικής κίνησης πρακτορείου. Γράφεται πριν από wallet,
 * κράτηση ή αποτέλεσμα αιτήματος, ώστε μια διακοπή ανάμεσα στα αρχεία να ολοκληρώνεται
 * στην επανεκκίνηση χωρίς διπλή χρέωση ή πίστωση.
 */
public record AgencyCommitIntent(
        String intentId,
        String kind,
        String requestId,
        String agencyCode,
        String bookingCode,
        String agencyRef,
        BigDecimal walletBefore,
        BigDecimal walletAfter,
        AgencyRequestResult result,
        String requestType,
        AgencyRequestDetails details,
        BigDecimal priorityScore,
        LocalDateTime receivedAt,
        List<String> ticketNumbers,
        boolean archived) {

    public AgencyCommitIntent(String intentId, String kind, String requestId, String agencyCode, String bookingCode,
            String agencyRef, BigDecimal walletBefore, BigDecimal walletAfter, AgencyRequestResult result,
            String requestType, AgencyRequestDetails details, BigDecimal priorityScore, LocalDateTime receivedAt,
            List<String> ticketNumbers) {
        this(intentId, kind, requestId, agencyCode, bookingCode, agencyRef, walletBefore, walletAfter,
                result, requestType, details, priorityScore, receivedAt, ticketNumbers, false);
    }

    public AgencyCommitIntent archive() {
        var time = result == null || result.processedAt() == null ? receivedAt : result.processedAt();
        return new AgencyCommitIntent(intentId, kind, requestId, agencyCode, bookingCode, null, walletBefore,
                walletAfter, null, null, null, null, time, List.of(), true);
    }

    public AgencyCommitIntent {
        ticketNumbers = ticketNumbers == null ? List.of() : List.copyOf(ticketNumbers);
    }
}
