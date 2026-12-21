package gr.tuc.tuclines.policy;

import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.operations.SystemConfig;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Η κανονική πολιτική επιστροφής (Booking.puml, refundByPolicy):
 * - καθυστέρηση του δρομολογίου ≥ 90 λεπτά: 100% του ναύλου,
 * - αλλιώς, με βάση την αρχική ώρα αναχώρησης:
 *   περισσότερο από 7 ημέρες πριν: 90%, από 7 ημέρες έως 24 ώρες: 50%, λιγότερο από 24 ώρες: 0%.
 * Οι λιμενικοί φόροι επιστρέφονται πάντα 100%. Το τέλος υπηρεσίας δεν επιστρέφεται
 * (ούτε σε καθυστέρηση, όπως στο Booking.puml: «τέλος 1,50 € όχι»). Πλήρη επιστροφή,
 * και του τέλους, δίνει η FullRefundPolicy για ακύρωση δρομολογίου.
 */
public class StandardRefundPolicy implements RefundPolicy {

    private static final Duration SEVEN_DAYS = Duration.ofDays(7);
    private static final Duration ONE_DAY = Duration.ofHours(24);
    private final SystemConfig config;

    public StandardRefundPolicy() {
        this(null);
    }

    public StandardRefundPolicy(SystemConfig config) {
        this.config = config;
    }

    @Override
    public BigDecimal refund(Ticket ticket, Trip trip, LocalDateTime now) {
        BigDecimal paidFare = ticket.getFare().subtract(ticket.getDiscountAmount());
        BigDecimal fareRefund = paidFare.multiply(fareRate(trip, now)).setScale(2, RoundingMode.HALF_UP);
        // Το σύνολο δεν ξεπερνά ποτέ την τελική τιμή του εισιτηρίου.
        return fareRefund.add(ticket.getPortFee()).min(ticket.getFinalPrice());
    }

    /** Το ποσοστό του ναύλου που επιστρέφεται, από 0 έως 1. */
    public BigDecimal fareRate(Trip trip, LocalDateTime now) {
        int thresholdMinutes = config == null ? 90 : config.getFreeCancelDelayMinutes();
        Duration delay = Duration.between(trip.getOriginalDepartureDateTime(), trip.getDepartureDateTime());
        if (delay.compareTo(Duration.ofMinutes(thresholdMinutes)) >= 0) {
            return BigDecimal.ONE;
        }
        Duration untilDeparture = Duration.between(now, trip.getOriginalDepartureDateTime());
        if (untilDeparture.compareTo(SEVEN_DAYS) > 0) {
            return new BigDecimal("0.90");
        }
        if (untilDeparture.compareTo(ONE_DAY) >= 0) {
            return new BigDecimal("0.50");
        }
        return BigDecimal.ZERO;
    }
}
