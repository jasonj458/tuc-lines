package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.util.List;

/** Εισιτήρια και ποσά που βλέπει ο πελάτης πριν επιβεβαιώσει ακύρωση. */
public record CancellationPreview(List<String> ticketNumbers, BigDecimal refundAmount, BigDecimal retainedAmount,
        BigDecimal extraCharge) {
    public CancellationPreview {
        ticketNumbers = List.copyOf(ticketNumbers);
    }
}
