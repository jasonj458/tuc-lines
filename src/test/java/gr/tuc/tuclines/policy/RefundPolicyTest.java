package gr.tuc.tuclines.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.network.NetworkFixtures;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Trip;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class RefundPolicyTest {

    private static final LocalDateTime DEPARTURE = NetworkFixtures.DEPARTURE;   // η αρχική ώρα αναχώρησης

    private final RefundPolicy standard = new StandardRefundPolicy();
    private final Trip trip = NetworkFixtures.trip(NetworkFixtures.bareRoute("R1"), "T1");

    /** Εισιτήριο: ναύλος 100, έκπτωση 20, λιμενικός φόρος 3, τέλος υπηρεσίας 1,50 (τελική τιμή 84,50). */
    private final PassengerTicket ticket = newTicket();

    private static PassengerTicket newTicket() {
        PassengerTicket t = new PassengerTicket("T1", "Maria Papadaki", "AB1", PassengerCategory.STUDENT, SeatCategory.DECK);
        t.setPrice(new BigDecimal("100"), new BigDecimal("20"), new BigDecimal("3"), new BigDecimal("1.50"));
        return t;
    }

    private BigDecimal refundDaysBefore(long days) {
        return standard.refund(ticket, trip, DEPARTURE.minusDays(days));
    }

    @Test
    void moreThanSevenDaysBeforeRefundsNinetyPercentPlusPortFee() {
        // 90% του πληρωμένου ναύλου (80) = 72, συν 3 λιμενικός φόρος
        assertEquals(new BigDecimal("75.00"), refundDaysBefore(10));
    }

    @Test
    void betweenSevenDaysAndOneDayRefundsHalf() {
        // 50% του 80 = 40, συν 3
        assertEquals(new BigDecimal("43.00"), refundDaysBefore(3));
    }

    @Test
    void lessThanOneDayRefundsOnlyThePortFee() {
        assertEquals(new BigDecimal("3.00"), standard.refund(ticket, trip, DEPARTURE.minusHours(5)));
    }

    @Test
    void delayOfNinetyMinutesRefundsTheWholeFare() {
        trip.reschedule(DEPARTURE.plusMinutes(90), trip.getArrivalDateTime().plusMinutes(90));
        // 100% του 80, συν 3, ακόμη και λίγο πριν την αναχώρηση. Το τέλος υπηρεσίας δεν επιστρέφεται.
        assertEquals(new BigDecimal("83.00"), standard.refund(ticket, trip, DEPARTURE.minusHours(1)));
    }

    @Test
    void shorterDelayDoesNotChangeTheRule() {
        trip.reschedule(DEPARTURE.plusMinutes(60), trip.getArrivalDateTime().plusMinutes(60));
        assertEquals(new BigDecimal("3.00"), standard.refund(ticket, trip, DEPARTURE.minusHours(1)));
    }

    @Test
    void fullPolicyRefundsTheFinalPrice() {
        assertEquals(new BigDecimal("84.50"), new FullRefundPolicy().refund(ticket, trip, DEPARTURE.minusHours(1)));
    }
}
