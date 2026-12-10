package gr.tuc.tuclines.service.stub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.interfaces.Availability;
import gr.tuc.tuclines.interfaces.BookingConfirmation;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.BookingSummary;
import gr.tuc.tuclines.interfaces.CancellationQuote;
import gr.tuc.tuclines.interfaces.Hold;
import gr.tuc.tuclines.interfaces.InventoryRequest;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentReceipt;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.PriceDifference;
import gr.tuc.tuclines.interfaces.PriceQuote;
import gr.tuc.tuclines.interfaces.PricingRequest;
import gr.tuc.tuclines.interfaces.RefundReceipt;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.interfaces.SeatRequest;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/**
 * Έλεγχοι των σταθερών stub υπηρεσιών με ντετερμινιστικό ρολόι.
 */
class StubServicesTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2027-07-05T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.of(2027, 7, 5, 10, 0);
    private static final LocalDate DEPARTURE = LocalDate.of(2027, 7, 10);

    private final StubInventoryService inventory = new StubInventoryService(CLOCK);
    private final StubPricingService pricing = new StubPricingService(CLOCK);
    private final StubPaymentService payments = new StubPaymentService(CLOCK);
    private final StubBookingService bookings =
            new StubBookingService(inventory, pricing, payments, CLOCK);

    @Test
    void availabilityReturnsFixedInventory() throws BookingException {
        Availability availability = inventory.availability("TRIP-1");

        assertEquals("TRIP-1", availability.tripCode());
        assertEquals(800, availability.seats(SeatCategory.DECK));
        assertEquals(300, availability.seats(SeatCategory.NUMBERED_SEAT));
        assertEquals(150, availability.vehicles(VehicleCategory.CAR));
        assertEquals(25, availability.vehicles(VehicleCategory.TRUCK));
        assertTrue(availability.salesOpen());
        assertThrows(UnsupportedOperationException.class,
                () -> availability.seats().put(SeatCategory.DECK, 1));
    }

    @Test
    void holdLastsFiveMinutes() throws BookingException {
        Hold hold = inventory.hold("TRIP-1", inventoryRequest());

        assertEquals("H1", hold.holdId());
        assertEquals("TRIP-1", hold.tripCode());
        assertEquals(NOW, hold.createdAt());
        assertEquals(NOW.plusMinutes(5), hold.expiresAt());
    }

    @Test
    void releaseRemovesTheHold() throws BookingException {
        Hold hold = inventory.hold("TRIP-1", inventoryRequest());

        inventory.release(hold.holdId());

        BookingException failure = assertThrows(BookingException.class,
                () -> inventory.release(hold.holdId()));
        assertEquals(BookingException.Reason.HOLD_NOT_FOUND, failure.reason());
    }

    @Test
    void inventoryRejectsBlankArguments() {
        BookingException blankTrip = assertThrows(BookingException.class,
                () -> inventory.availability(" "));
        assertEquals(BookingException.Reason.INVALID_REQUEST, blankTrip.reason());

        BookingException blankHold = assertThrows(BookingException.class,
                () -> inventory.release(null));
        assertEquals(BookingException.Reason.INVALID_REQUEST, blankHold.reason());
    }

    @Test
    void quoteUsesTheFixedTariff() throws BookingException {
        PriceQuote quote = pricing.quote(pricingRequest());

        assertEquals(new BigDecimal("153.00"), quote.totalAmount());
        assertEquals(new BigDecimal("80.00"), quote.fareTotal());
        assertEquals(new BigDecimal("10.00"), quote.portFeeTotal());
        assertEquals(new BigDecimal("3.00"), quote.serviceFeeTotal());
        assertEquals(new BigDecimal("0.00"), quote.discountTotal());
        assertEquals(NOW.plusMinutes(5), quote.validUntil());
        assertEquals(2, quote.passengers().size());
        assertEquals(new BigDecimal("46.50"), quote.passengers().get(0).finalPrice());
        assertEquals(1, quote.vehicles().size());
        assertEquals(new BigDecimal("60.00"), quote.vehicles().get(0).fare());
    }

    @Test
    void chargeAndRefundAlwaysSucceed() throws BookingException {
        PaymentReceipt first = payments.charge(
                new PaymentRequest("B1", new BigDecimal("153"), PaymentMethodType.CARD));
        PaymentReceipt second = payments.charge(
                new PaymentRequest("B2", new BigDecimal("46.50"), PaymentMethodType.IRIS));
        RefundReceipt refund = payments.refund(
                new RefundRequest("B1", new BigDecimal("20"), "Δοκιμή"));

        assertEquals(TransactionStatus.SUCCEEDED, first.status());
        assertEquals(new BigDecimal("153.00"), first.amount());
        assertEquals(NOW, first.paidAt());
        assertNotEquals(first.transactionId(), second.transactionId());
        assertEquals(TransactionStatus.SUCCEEDED, refund.status());
        assertEquals(new BigDecimal("20.00"), refund.amount());
    }

    @Test
    void createBookingHoldsSeatsAndLocksThePrice() throws BookingException {
        PendingBooking booking = bookings.createBooking(bookingRequest());

        assertEquals("B1", booking.bookingCode());
        assertEquals("customer1", booking.customerUsername());
        assertEquals("TRIP-1", booking.hold().tripCode());
        assertEquals(NOW.plusMinutes(5), booking.hold().expiresAt());
        assertEquals(new BigDecimal("153.00"), booking.quote().totalAmount());
    }

    @Test
    void confirmIssuesOneTicketPerPassenger() throws BookingException {
        PendingBooking booking = bookings.createBooking(bookingRequest());

        BookingConfirmation confirmation = bookings.confirmBooking(
                booking.bookingCode(), paymentFor(booking));

        assertEquals(BookingStatus.CONFIRMED, confirmation.status());
        assertEquals(List.of("T1", "T2"), confirmation.ticketNumbers());
        assertEquals(new BigDecimal("153.00"), confirmation.totalAmount());
        assertEquals(NOW, confirmation.issuedAt());
    }

    @Test
    void confirmRejectsAmountMismatch() throws BookingException {
        PendingBooking booking = bookings.createBooking(bookingRequest());

        BookingException failure = assertThrows(BookingException.class,
                () -> bookings.confirmBooking(booking.bookingCode(),
                        new PaymentRequest(booking.bookingCode(),
                                new BigDecimal("100.00"), PaymentMethodType.CARD)));

        assertEquals(BookingException.Reason.INVALID_REQUEST, failure.reason());
    }

    @Test
    void confirmTwiceReportsAlreadyIssued() throws BookingException {
        PendingBooking booking = bookings.createBooking(bookingRequest());
        bookings.confirmBooking(booking.bookingCode(), paymentFor(booking));

        BookingException failure = assertThrows(BookingException.class,
                () -> bookings.confirmBooking(booking.bookingCode(), paymentFor(booking)));

        assertEquals(BookingException.Reason.ALREADY_ISSUED, failure.reason());
    }

    @Test
    void cancelPendingReleasesWithoutRefund() throws BookingException {
        PendingBooking booking = bookings.createBooking(bookingRequest());

        CancellationQuote quote = bookings.cancelBooking(booking.bookingCode(), List.of());

        assertEquals(new BigDecimal("0.00"), quote.refundAmount());
        assertEquals(new BigDecimal("0.00"), quote.retainedAmount());
        BookingException failure = assertThrows(BookingException.class,
                () -> bookings.confirmBooking(booking.bookingCode(), paymentFor(booking)));
        assertEquals(BookingException.Reason.BOOKING_NOT_FOUND, failure.reason());
    }

    @Test
    void cancelConfirmedRefundsNinetyPercent() throws BookingException {
        BookingConfirmation confirmation = confirmNewBooking();

        CancellationQuote quote = bookings.cancelBooking(confirmation.bookingCode(), List.of());

        assertEquals(new BigDecimal("137.70"), quote.refundAmount());
        assertEquals(new BigDecimal("15.30"), quote.retainedAmount());
        assertThrows(BookingException.class,
                () -> bookings.cancelBooking(confirmation.bookingCode(), List.of()));
    }

    @Test
    void partialCancellationRefundsOnlyTheCancelledShare() throws BookingException {
        BookingConfirmation confirmation = confirmNewBooking();
        String canceledTicket = confirmation.ticketNumbers().get(0);

        CancellationQuote quote = bookings.cancelBooking(
                confirmation.bookingCode(), List.of(canceledTicket));

        assertEquals(new BigDecimal("68.85"), quote.refundAmount());
        assertEquals(new BigDecimal("7.65"), quote.retainedAmount());

        BookingException failure = assertThrows(BookingException.class,
                () -> bookings.renamePassenger(confirmation.bookingCode(), canceledTicket, "Νέο Όνομα"));
        assertEquals(BookingException.Reason.TICKET_NOT_FOUND, failure.reason());

        BookingSummary summary = bookings.renamePassenger(
                confirmation.bookingCode(), confirmation.ticketNumbers().get(1), "Νέο Όνομα");
        assertEquals(1, summary.passengerCount());
        assertEquals(new BigDecimal("76.50"), summary.totalAmount());
    }

    @Test
    void renameWorksOnlyAfterIssue() throws BookingException {
        PendingBooking booking = bookings.createBooking(bookingRequest());

        BookingException notYet = assertThrows(BookingException.class,
                () -> bookings.renamePassenger(booking.bookingCode(), "T1", "Νέο Όνομα"));
        assertEquals(BookingException.Reason.NOT_MODIFIABLE, notYet.reason());

        BookingConfirmation confirmation = bookings.confirmBooking(
                booking.bookingCode(), paymentFor(booking));
        BookingSummary summary = bookings.renamePassenger(
                confirmation.bookingCode(), confirmation.ticketNumbers().get(0), "Νέο Όνομα");

        assertEquals(BookingStatus.CONFIRMED, summary.status());
        assertEquals(2, summary.passengerCount());
    }

    @Test
    void categoryChangeQuotesAFixedFee() throws BookingException {
        BookingConfirmation confirmation = confirmNewBooking();
        String ticket = confirmation.ticketNumbers().get(0);

        PriceDifference same = bookings.quoteCategoryChange(
                confirmation.bookingCode(), ticket, SeatCategory.DECK);
        PriceDifference upgrade = bookings.quoteCategoryChange(
                confirmation.bookingCode(), ticket, SeatCategory.CABIN_2_BED);

        assertEquals(0, same.amountDue().signum());
        assertFalse(same.requiresPayment());
        assertEquals(new BigDecimal("25.00"), upgrade.amountDue());
        assertTrue(upgrade.requiresPayment());

        bookings.changeCategory(confirmation.bookingCode(), ticket, SeatCategory.CABIN_2_BED);

        assertEquals(0, bookings.quoteCategoryChange(
                confirmation.bookingCode(), ticket, SeatCategory.CABIN_2_BED).amountDue().signum());
        assertEquals(new BigDecimal("25.00"), bookings.quoteCategoryChange(
                confirmation.bookingCode(), ticket, SeatCategory.DECK).amountDue());
    }

    @Test
    void unknownBookingsFailWithNotFound() {
        assertEquals(BookingException.Reason.BOOKING_NOT_FOUND,
                assertThrows(BookingException.class,
                        () -> bookings.cancelBooking("B404", List.of())).reason());
        assertEquals(BookingException.Reason.BOOKING_NOT_FOUND,
                assertThrows(BookingException.class,
                        () -> bookings.renamePassenger("B404", "T1", "Όνομα")).reason());
        assertEquals(BookingException.Reason.BOOKING_NOT_FOUND,
                assertThrows(BookingException.class,
                        () -> bookings.quoteCategoryChange("B404", "T1", SeatCategory.DECK)).reason());
    }

    private BookingConfirmation confirmNewBooking() throws BookingException {
        PendingBooking booking = bookings.createBooking(bookingRequest());
        return bookings.confirmBooking(booking.bookingCode(), paymentFor(booking));
    }

    private static PaymentRequest paymentFor(PendingBooking booking) {
        return new PaymentRequest(booking.bookingCode(), booking.quote().totalAmount(),
                PaymentMethodType.CARD);
    }

    private static InventoryRequest inventoryRequest() {
        return new InventoryRequest(
                List.of(new SeatRequest(SeatCategory.DECK, 2)),
                List.of(vehicle()));
    }

    private static PricingRequest pricingRequest() {
        return new PricingRequest("TRIP-1", "R-1", DEPARTURE,
                List.of(passenger("Μαρία"), passenger("Νίκος")),
                List.of(vehicle()), null);
    }

    private static BookingRequest bookingRequest() {
        return new BookingRequest("TRIP-1", "R-1", DEPARTURE, "customer1",
                List.of(passenger("Μαρία"), passenger("Νίκος")),
                List.of(vehicle()), null);
    }

    private static PassengerRequest passenger(String name) {
        return new PassengerRequest(name, LocalDate.of(1990, 1, 1),
                PassengerCategory.ADULT, SeatCategory.DECK, null, null);
    }

    private static VehicleRequest vehicle() {
        return new VehicleRequest(VehicleCategory.CAR, "ABC-1234", 0);
    }
}
