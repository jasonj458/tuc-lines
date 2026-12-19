package gr.tuc.tuclines.model.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        assertEquals(newBooking(), newBooking());
    }
}
