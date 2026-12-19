package gr.tuc.tuclines.model.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.simulation.SystemClock;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Μεταβάσεις του Booking.puml. Ο χρόνος ελέγχεται από το SystemClock. */
class BookingTransitionsTest {

    private final SystemClock clock = SystemClock.getInstance();
    private Booking booking;
    private PassengerTicket first;
    private PassengerTicket second;

    @BeforeEach
    void setUp() {
        clock.setTime(BookingFixtures.CREATED);          // τώρα = δημιουργία, λήξη σε 5'
        booking = BookingFixtures.booking("B1");
        first = ticket("T1");
        second = ticket("T2");
        booking.addTicket(first);
        booking.addTicket(second);
    }

    @AfterEach
    void backToRealTime() {
        clock.useRealTime();
    }

    private static PassengerTicket ticket(String number) {
        return new PassengerTicket(number, "Nikos " + number, "ID" + number, PassengerCategory.ADULT, SeatCategory.DECK);
    }

    private static Payment charge(String id) {
        Payment payment = new Payment(id, TransactionType.CHARGE, BigDecimal.TEN, BookingFixtures.CREATED);
        payment.setStatus(TransactionStatus.SUCCEEDED);
        return payment;
    }

    private static Payment failedCharge(String id) {
        Payment payment = new Payment(id, TransactionType.CHARGE, BigDecimal.TEN, BookingFixtures.CREATED);
        payment.setStatus(TransactionStatus.FAILED);
        return payment;
    }

    @Test
    void paymentInTimeConfirms() {
        assertTrue(booking.confirmPayment(charge("P1")));
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
    }

    @Test
    void paymentFailedKeepsPending() {
        booking.paymentFailed(failedCharge("P1"));
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals(1, booking.getPayments().size());
    }

    @Test
    void onlySucceededChargeConfirms() {
        Payment pending = new Payment("P1", TransactionType.CHARGE, BigDecimal.TEN, BookingFixtures.CREATED);
        assertThrows(IllegalArgumentException.class, () -> booking.confirmPayment(pending));
        assertThrows(IllegalArgumentException.class, () -> booking.paymentFailed(charge("P2")));
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertTrue(booking.getPayments().isEmpty());
    }

    @Test
    void rejectedConfirmationDoesNotRecordPayment() {
        booking.confirmForAgency();
        assertThrows(IllegalStateException.class, () -> booking.confirmPayment(charge("P1")));
        assertTrue(booking.getPayments().isEmpty());
    }

    @Test
    void expiresOnlyAfterExpiresAt() {
        assertFalse(booking.expireIfOverdue());
        clock.advanceHours(1);                          // πέρασαν τα 5'
        assertTrue(booking.expireIfOverdue());
        assertEquals(BookingStatus.EXPIRED, booking.getStatus());
    }

    @Test
    void latePaymentMustBeReversed() {
        clock.advanceHours(1);
        assertFalse(booking.confirmPayment(charge("P1")));
        assertEquals(BookingStatus.EXPIRED, booking.getStatus());
    }

    @Test
    void agencyIssueOnExpiredBookingExpiresIt() {
        clock.advanceHours(1);
        assertFalse(booking.confirmForAgency());
        assertEquals(BookingStatus.EXPIRED, booking.getStatus());
    }

    @Test
    void cancelWholeBooking() {
        booking.confirmForAgency();
        booking.cancel();
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertEquals(TicketStatus.CANCELLED, first.getStatus());
        assertEquals(TicketStatus.CANCELLED, second.getStatus());
    }

    @Test
    void cancelSomeTicketsKeepsConfirmedUntilNoneLeft() {
        booking.confirmForAgency();
        booking.cancelTickets(List.of(first));
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        booking.cancelTickets(List.of(second));
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
    }

    @Test
    void cancelTicketsRejectsBadInput() {
        booking.confirmForAgency();
        PassengerTicket foreign = ticket("T1");          // ίδιος αριθμός, άλλο αντικείμενο
        assertThrows(IllegalArgumentException.class, () -> booking.cancelTickets(List.of()));
        assertThrows(IllegalArgumentException.class, () -> booking.cancelTickets(List.of(foreign)));
        booking.cancelTickets(List.of(first));
        assertThrows(IllegalStateException.class, () -> booking.cancelTickets(List.of(first)));   // ήδη ακυρωμένο
    }

    @Test
    void cancelAfterCheckInClosesIsRejected() {
        booking.confirmForAgency();
        booking.getTrip().setStatus(TripStatus.CHECK_IN_CLOSED);
        assertThrows(IllegalStateException.class, booking::cancel);
        assertThrows(IllegalStateException.class, () -> booking.cancelTickets(List.of(first)));
    }

    @Test
    void lastCancellationAlsoCancelsNoShows() {
        booking.confirmForAgency();
        booking.cancelTickets(List.of(first));
        second.setStatus(TicketStatus.NO_SHOW);
        // δεν μένει ενεργό εισιτήριο· μια νέα ακύρωση δεν έχει τι να ακυρώσει
        assertThrows(IllegalStateException.class, () -> booking.cancelTickets(List.of(second)));
    }

    @Test
    void boardingListNeedsClosedCheckIn() {
        booking.confirmForAgency();
        assertThrows(IllegalStateException.class, booking::boardingListFinalized);
    }

    @Test
    void boardingListMarksNoShows() {
        booking.confirmForAgency();
        booking.getTrip().setStatus(TripStatus.CHECK_IN_CLOSED);
        first.checkIn();
        List<Ticket> noShows = booking.boardingListFinalized();
        assertEquals(List.of(second), noShows);
        assertEquals(TicketStatus.NO_SHOW, second.getStatus());
        assertEquals(TicketStatus.ACTIVE, first.getStatus());
    }

    @Test
    void tripEventsCancelOrComplete() {
        booking.confirmForAgency();
        booking.tripCompleted();
        assertEquals(BookingStatus.COMPLETED, booking.getStatus());

        Booking other = BookingFixtures.booking("B2");
        other.addTicket(ticket("T3"));
        other.confirmForAgency();
        other.tripCancelled();
        assertEquals(BookingStatus.CANCELLED, other.getStatus());
    }

    @Test
    void illegalTransitionsThrow() {
        // από PENDING δεν επιτρέπονται ακύρωση ή ολοκλήρωση
        assertThrows(IllegalStateException.class, booking::cancel);
        assertThrows(IllegalStateException.class, booking::tripCompleted);
        // τελική κατάσταση: τίποτα δεν αλλάζει
        booking.confirmForAgency();
        booking.tripCompleted();
        assertThrows(IllegalStateException.class, booking::cancel);
        assertThrows(IllegalStateException.class, booking::confirmForAgency);
    }
}
