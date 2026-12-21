package gr.tuc.tuclines.policy;

import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.operations.SystemConfig;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Η κανονική πολιτική επιστροφής (BR-020 / FR-29):
 * - καθυστέρηση του δρομολογίου ≥ 90 λεπτά: 100% της τελικής τιμής, μαζί με το τέλος υπηρεσίας,
 * - αλλιώς, με βάση την αρχική ώρα αναχώρησης:
 *   περισσότερο από 7 ημέρες πριν: 90%, από 7 ημέρες έως 24 ώρες: 50%, λιγότερο από 24 ώρες: 0%.
 * Οι λιμενικοί φόροι επιστρέφονται πάντα 100%. Το τέλος υπηρεσίας δεν επιστρέφεται
 * στις συνηθισμένες ακυρώσεις του πελάτη. Πλήρη επιστροφή δίνει και η FullRefundPolicy
 * για ακύρωση δρομολογίου.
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
        if (qualifiesForDelayRefund(trip)) {
            return ticket.getFinalPrice();
        }
        BigDecimal paidFare = ticket.getFare().subtract(ticket.getDiscountAmount());
        BigDecimal fareRefund = paidFare.multiply(fareRate(trip, now)).setScale(2, RoundingMode.HALF_UP);
        // Το σύνολο δεν ξεπερνά ποτέ την τελική τιμή του εισιτηρίου.
        return fareRefund.add(ticket.getPortFee()).min(ticket.getFinalPrice());
    }

    /** Το ποσοστό του ναύλου που επιστρέφεται, από 0 έως 1. */
    public BigDecimal fareRate(Trip trip, LocalDateTime now) {
        if (qualifiesForDelayRefund(trip)) {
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

    private boolean qualifiesForDelayRefund(Trip trip) {
        int thresholdMinutes = config == null ? 90 : config.getFreeCancelDelayMinutes();
        Duration delay = Duration.between(trip.getOriginalDepartureDateTime(), trip.getDepartureDateTime());
        return delay.compareTo(Duration.ofMinutes(thresholdMinutes)) >= 0;
    }
}
