package gr.tuc.tuclines.model.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class BookingFieldsTest {

    private static final LocalDateTime CREATED = BookingFixtures.CREATED;

    private Booking newBooking() {
        return BookingFixtures.booking("B1");
    }

    private PassengerTicket adult(String number) {
        return new PassengerTicket(number, "Maria Papadaki", "AB123456", PassengerCategory.ADULT, SeatCategory.DECK);
    }

    @Test
    void newBookingIsPendingAndEmpty() {
        Booking booking = newBooking();
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals(BigDecimal.ZERO, booking.getTotalAmount());
        assertThrows(IllegalStateException.class, booking::validate);   // 1..* εισιτήρια
    }

    @Test
    void finalPriceAndTotalAreComputed() {
        Booking booking = newBooking();
        PassengerTicket ticket = adult("T1");
        // 40 - 4 + 3 + 1.50 = 40.50
        ticket.setPrice(new BigDecimal("40.00"), new BigDecimal("4.00"), new BigDecimal("3.00"), new BigDecimal("1.50"));
        booking.addTicket(ticket);

        assertEquals(new BigDecimal("40.50"), ticket.getFinalPrice());
        assertEquals(new BigDecimal("40.50"), booking.getTotalAmount());
        assertSame(booking, ticket.getBooking());
        booking.validate();
    }

    @Test
    void ticketBelongsToOneBookingOnly() {
        PassengerTicket ticket = adult("T1");
        newBooking().addTicket(ticket);
        assertThrows(IllegalArgumentException.class, () -> newBooking().addTicket(ticket));
    }

    @Test
    void vehicleNeedsDriver() {
        PassengerTicket driver = adult("T1");
        VehicleTicket car = new VehicleTicket("T2", "XNA-1234", VehicleCategory.CAR, driver);
        assertSame(driver, car.getDriver());
        assertThrows(NullPointerException.class, () -> new VehicleTicket("T3", "XNA-1", VehicleCategory.CAR, null));
    }

    @Test
    void paymentStartsPendingAndLinksToBooking() {
        Booking booking = newBooking();
        Payment payment = new Payment("P1", TransactionType.CHARGE, new BigDecimal("40.50"), CREATED);
        booking.addPayment(payment);
        assertEquals(TransactionStatus.PENDING, payment.getStatus());
        assertSame(booking, payment.getBooking());
        assertTrue(booking.getPayments().contains(payment));
    }

    @Test
    void checkInOnlyForActiveTicket() {
        PassengerTicket ticket = adult("T1");
        ticket.checkIn();
        assertTrue(ticket.isCheckedIn());

        PassengerTicket cancelled = adult("T2");
        cancelled.setStatus(TicketStatus.CANCELLED);
        assertThrows(IllegalStateException.class, cancelled::checkIn);
    }

    @Test
    void equalityById() {
        assertEquals(adult("T1"), adult("T1"));
        assertNotEquals(adult("T1"), adult("T2"));
        assertEquals(newBooking(), newBooking());
        assertNotEquals(newBooking(), BookingFixtures.booking("B2"));
    }

    @Test
    void priceChangeUpdatesBookingTotal() {
        Booking booking = newBooking();
        PassengerTicket ticket = adult("T1");
        booking.addTicket(ticket);
        ticket.setPrice(new BigDecimal("30"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(new BigDecimal("30"), booking.getTotalAmount());
    }

    @Test
    void invalidPricesAreRejected() {
        PassengerTicket ticket = adult("T1");
        assertThrows(IllegalArgumentException.class, () ->
                ticket.setPrice(new BigDecimal("-1"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () ->
                ticket.setPrice(BigDecimal.TEN, new BigDecimal("11"), BigDecimal.ZERO, BigDecimal.ZERO));
    }

    @Test
    void duplicateTicketNumberIsRejected() {
        Booking booking = newBooking();
        booking.addTicket(adult("T1"));
        assertThrows(IllegalArgumentException.class, () -> booking.addTicket(adult("T1")));
    }

    @Test
    void vehicleDriverMustBeInTheSameBooking() {
        Booking booking = newBooking();
        PassengerTicket driver = adult("T1");
        VehicleTicket car = new VehicleTicket("T2", "XNA-1234", VehicleCategory.CAR, driver);
        assertThrows(IllegalArgumentException.class, () -> booking.addTicket(car));   // ο οδηγός δεν έχει προστεθεί
        booking.addTicket(driver);
        booking.addTicket(car);
        assertEquals(2, booking.getTickets().size());
    }

    @Test
    void paymentBelongsToOneBookingAndIsListedOnce() {
        Booking booking = newBooking();
        Payment payment = new Payment("P1", TransactionType.CHARGE, BigDecimal.TEN, CREATED);
        booking.addPayment(payment);
        booking.addPayment(payment);
        assertEquals(1, booking.getPayments().size());
        assertThrows(IllegalArgumentException.class, () -> BookingFixtures.booking("B2").addPayment(payment));
    }

    @Test
    void paymentStatusIsFinal() {
        Payment payment = new Payment("P1", TransactionType.CHARGE, BigDecimal.TEN, CREATED);
        payment.setStatus(TransactionStatus.SUCCEEDED);
        assertThrows(IllegalStateException.class, () -> payment.setStatus(TransactionStatus.FAILED));
    }

    @Test
    void reversalCannotBeCircular() {
        Payment a = new Payment("A", TransactionType.CHARGE, BigDecimal.TEN, CREATED);
        Payment b = new Payment("B", TransactionType.REVERSAL, BigDecimal.TEN, CREATED);
        assertThrows(IllegalArgumentException.class, () -> a.setReverses(a));
        b.setReverses(a);
        assertThrows(IllegalArgumentException.class, () -> a.setReverses(b));
    }

    @Test
    void discountRuleValuesAreValidated() {
        assertThrows(IllegalArgumentException.class, () ->
                new DiscountRule("R1", DiscountType.PROMO_PERCENTAGE, new BigDecimal("150"), null));
        assertThrows(NullPointerException.class, () ->
                new DiscountRule("R2", DiscountType.PROMO_FIXED_AMOUNT, null, null));
        new DiscountRule("R3", DiscountType.PROMO_FIXED_AMOUNT, null, new BigDecimal("5"));
    }
}
