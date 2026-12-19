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
import java.util.Collections;
import java.util.List;
import java.util.UUID;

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
import gr.tuc.tuclines.interfaces.PaymentService;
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
        assertEquals(new BigDecimal("140.00"), quote.fareTotal());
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
    void groupBookingIsRejectedBeforeHoldingSeats() throws BookingException {
        var passenger = new PassengerRequest("Ενήλικας", LocalDate.of(1990, 1, 1),
                PassengerCategory.ADULT, SeatCategory.DECK, null, null);
        var group = new BookingRequest("TRIP-1", "R-1", DEPARTURE, "customer",
                Collections.nCopies(10, passenger), List.of(), null);
        int initialSeats = inventory.availability("TRIP-1").seats(SeatCategory.DECK);

        assertEquals(BookingException.Reason.GROUP_LIMIT_EXCEEDED,
                assertThrows(BookingException.class, () -> bookings.createBooking(group)).reason());
        assertEquals(initialSeats, inventory.availability("TRIP-1").seats(SeatCategory.DECK));

        var regular = new BookingRequest("TRIP-1", "R-1", DEPARTURE, "customer",
                group.passengers().subList(0, 9), List.of(), null);
        var pending = bookings.createBooking(regular);
        assertEquals(9, pending.quote().passengers().size());
        assertEquals(initialSeats - 9, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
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
    void confirmIssuesOneTicketPerPassengerAndVehicle() throws BookingException {
        PendingBooking booking = bookings.createBooking(bookingRequest());

        BookingConfirmation confirmation = bookings.confirmBooking(
                booking.bookingCode(), paymentFor(booking));

        assertEquals(BookingStatus.CONFIRMED, confirmation.status());
        assertEquals(List.of("T1", "T2", "T3"), confirmation.ticketNumbers());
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
        String canceledTicket = confirmation.ticketNumbers().get(1);

        CancellationQuote quote = bookings.cancelBooking(
                confirmation.bookingCode(), List.of(canceledTicket));

        assertEquals(new BigDecimal("41.85"), quote.refundAmount());
        assertEquals(new BigDecimal("4.65"), quote.retainedAmount());

        BookingException failure = assertThrows(BookingException.class,
                () -> bookings.renamePassenger(confirmation.bookingCode(), canceledTicket, "Νέο Όνομα"));
        assertEquals(BookingException.Reason.TICKET_NOT_FOUND, failure.reason());

        BookingSummary summary = bookings.renamePassenger(
                confirmation.bookingCode(), confirmation.ticketNumbers().get(0), "Νέο Όνομα");
        assertEquals(1, summary.passengerCount());
        assertEquals(new BigDecimal("106.50"), summary.totalAmount());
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
    void categoryChangeUsesSignedFareDifference() throws BookingException {
        BookingConfirmation confirmation = confirmNewBooking();
        String ticket = confirmation.ticketNumbers().get(0);

        PriceDifference same = bookings.quoteCategoryChange(
                confirmation.bookingCode(), ticket, SeatCategory.DECK);
        PriceDifference upgrade = bookings.quoteCategoryChange(
                confirmation.bookingCode(), ticket, SeatCategory.CABIN_2_BED);

        assertEquals(0, same.amountDue().signum());
        assertFalse(same.requiresPayment());
        assertEquals(new BigDecimal("80.00"), upgrade.amountDue());
        assertTrue(upgrade.requiresPayment());

        bookings.changeCategory(upgrade);

        assertEquals(0, bookings.quoteCategoryChange(
                confirmation.bookingCode(), ticket, SeatCategory.CABIN_2_BED).amountDue().signum());
        assertEquals(new BigDecimal("-80.00"), bookings.quoteCategoryChange(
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

    @Test
    void invalidCancellationNeverReleasesOrRefunds() throws BookingException {
        confirmNewBooking();
        for (List<String> selection : List.of(List.of("T2", "T2"), List.of("T2", "unknown"),
                List.of("T1"), List.of(" "), java.util.Arrays.asList("T2", null))) {
            assertThrows(BookingException.class, () -> bookings.cancelBooking("B1", selection));
        }
        assertThrows(BookingException.class, () -> bookings.cancelBooking("B1", null));
        assertEquals(798, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals(new BigDecimal("137.70"), bookings.cancelBooking("B1", List.of()).refundAmount());
        assertEquals(800, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals(150, inventory.availability("TRIP-1").vehicles(VehicleCategory.CAR));
    }

    @Test
    void driverAndVehicleCanBeCancelledTogether() throws BookingException {
        confirmNewBooking();
        assertThrows(BookingException.class, () -> bookings.renamePassenger("B1", "T3", "Όνομα"));
        var result = bookings.cancelBooking("B1", List.of("T3", "T1"));
        assertEquals(new BigDecimal("95.85"), result.refundAmount());
        assertEquals(799, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals(150, inventory.availability("TRIP-1").vehicles(VehicleCategory.CAR));
        assertEquals(new BigDecimal("41.85"), bookings.cancelBooking("B1", List.of()).refundAmount());
    }

    @Test
    void invalidDriversAndDuplicatePlatesFailBeforeHold() throws BookingException {
        var young = new PassengerRequest("Α", DEPARTURE.minusYears(18).plusDays(1),
                PassengerCategory.ADULT, SeatCategory.DECK, null, null);
        for (var vehicles : List.of(List.of(new VehicleRequest(VehicleCategory.CAR, "A", 2)),
                List.of(vehicle(), new VehicleRequest(VehicleCategory.CAR, "B", 0)),
                List.of(vehicle(), new VehicleRequest(VehicleCategory.CAR, "abc-1234 ", 1)))) {
            assertThrows(BookingException.class, () -> bookings.createBooking(new BookingRequest(
                    "TRIP-1", "R", DEPARTURE, "user", bookingRequest().passengers(), vehicles, null)));
        }
        assertThrows(BookingException.class, () -> bookings.createBooking(new BookingRequest(
                "TRIP-1", "R", DEPARTURE, "user", List.of(young), List.of(vehicle()), null)));
        assertEquals(800, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
    }

    @Test
    void noPartialHoldOnOverflowOrPricingFailure() throws BookingException {
        var overflow = new InventoryRequest(List.of(new SeatRequest(SeatCategory.DECK, 1),
                new SeatRequest(SeatCategory.DECK, Integer.MAX_VALUE)), List.of());
        assertEquals(BookingException.Reason.NO_AVAILABILITY,
                assertThrows(BookingException.class, () -> inventory.hold("TRIP-1", overflow)).reason());
        var service = new StubBookingService(inventory, request -> {
            throw new BookingException("pricing", BookingException.Reason.INVALID_REQUEST);
        }, payments, CLOCK);
        assertThrows(BookingException.class, () -> service.createBooking(bookingRequest()));
        assertEquals(800, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
    }

    @Test
    void concurrentRequestsCannotBothTakeTheLastSeat() throws Exception {
        inventory.hold("TRIP-1", new InventoryRequest(
                List.of(new SeatRequest(SeatCategory.DECK, 799)), List.of()));
        var start = new java.util.concurrent.CyclicBarrier(2);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.Callable<Integer> attempt = () -> {
            start.await(5, java.util.concurrent.TimeUnit.SECONDS);
            try {
                inventory.hold("TRIP-1", new InventoryRequest(
                        List.of(new SeatRequest(SeatCategory.DECK, 1)), List.of()));
                return 1;
            } catch (BookingException ex) {
                assertEquals(BookingException.Reason.NO_AVAILABILITY, ex.reason());
                return 0;
            }
        };
        try {
            var first = pool.submit(attempt);
            var second = pool.submit(attempt);
            assertEquals(1, first.get(10, java.util.concurrent.TimeUnit.SECONDS)
                    + second.get(10, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
        assertEquals(0, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals(800, inventory.availability("TRIP-2").seats(SeatCategory.DECK));
    }

    @Test
    void paymentRunsOutsideTheInventoryLock() throws Exception {
        var chargeStarted = new java.util.concurrent.CountDownLatch(1);
        var releaseCharge = new java.util.concurrent.CountDownLatch(1);
        var delegate = new StubPaymentService(CLOCK);
        var blockingPayments = new PaymentService() {
            @Override
            public PaymentReceipt charge(PaymentRequest request, UUID attemptId) throws BookingException {
                chargeStarted.countDown();
                try {
                    if (!releaseCharge.await(5, java.util.concurrent.TimeUnit.SECONDS)) {
                        throw new BookingException("timeout", BookingException.Reason.PAYMENT_UNRESOLVED);
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new BookingException("interrupted", BookingException.Reason.PAYMENT_UNRESOLVED,
                            interrupted);
                }
                return delegate.charge(request, attemptId);
            }

            @Override
            public RefundReceipt refund(RefundRequest request, UUID attemptId) throws BookingException {
                return delegate.refund(request, attemptId);
            }

            @Override
            public boolean hasNoPaymentEffect(UUID attemptId) {
                return delegate.hasNoPaymentEffect(attemptId);
            }
        };
        var service = new StubBookingService(inventory, pricing, blockingPayments, CLOCK);
        var pending = service.createBooking(bookingRequest());
        var confirmExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
        var inventoryExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            var confirmation = confirmExecutor.submit(
                    () -> service.confirmBooking(pending.bookingCode(), paymentFor(pending)));
            assertTrue(chargeStarted.await(2, java.util.concurrent.TimeUnit.SECONDS));

            var availability = inventoryExecutor.submit(() -> inventory.availability("TRIP-1"));
            assertEquals(798, availability.get(2, java.util.concurrent.TimeUnit.SECONDS)
                    .seats(SeatCategory.DECK));

            releaseCharge.countDown();
            assertEquals(3, confirmation.get(2, java.util.concurrent.TimeUnit.SECONDS)
                    .ticketNumbers().size());
        } finally {
            releaseCharge.countDown();
            confirmExecutor.shutdownNow();
            inventoryExecutor.shutdownNow();
        }
    }

    private static class TestClock extends Clock {
        private Instant time = CLOCK.instant();

        @Override public Instant instant() { return time; }
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return Clock.fixed(time, zone); }
    }

    @Test
    void expirationIsStrictAndIssuedSeatsSurviveCleanup() throws BookingException {
        var clock = new TestClock();
        var seats = new StubInventoryService(clock);
        var service = new StubBookingService(seats, new StubPricingService(clock), payments, clock);
        var first = service.createBooking(bookingRequest());
        var second = service.createBooking(bookingRequest());
        clock.time = clock.time.plusSeconds(300);
        service.confirmBooking("B1", paymentFor(first));
        clock.time = clock.time.plusNanos(1);
        assertEquals(798, seats.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals(BookingException.Reason.HOLD_EXPIRED, assertThrows(BookingException.class,
                () -> service.confirmBooking("B2", paymentFor(second))).reason());
        assertEquals("TXN-2", payments.charge(paymentFor(second)).transactionId());
        service.cancelBooking("B1", List.of());
        assertEquals(800, seats.availability("TRIP-1").seats(SeatCategory.DECK));
    }

    @Test
    void priceCanExpireBeforeTheHold() throws BookingException {
        var clock = new TestClock();
        var earlier = Clock.offset(CLOCK, java.time.Duration.ofSeconds(-5));
        var service = new StubBookingService(inventory, new StubPricingService(earlier), payments, clock);
        var pending = service.createBooking(bookingRequest());
        clock.time = clock.time.plusSeconds(296);
        assertEquals(BookingException.Reason.HOLD_EXPIRED, assertThrows(BookingException.class,
                () -> service.confirmBooking("B1", paymentFor(pending))).reason());
        assertEquals(800, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals("TXN-1", payments.charge(paymentFor(pending)).transactionId());
    }

    @Test
    void stubPaymentNeverTreatsUnknownAttemptAsReconciled() throws BookingException {
        UUID charged = UUID.randomUUID();
        payments.charge(new PaymentRequest("B1", new BigDecimal("10.00"), PaymentMethodType.CARD), charged);

        assertFalse(payments.hasNoPaymentEffect(charged));
        assertFalse(payments.hasNoPaymentEffect(UUID.randomUUID()));
    }

    @Test
    void replayingPaymentAttemptsReturnsTheOriginalReceipt() throws BookingException {
        var charge = new PaymentRequest("B1", new BigDecimal("10.00"), PaymentMethodType.CARD);
        var refund = new RefundRequest("B1", new BigDecimal("5.00"), "Δοκιμή");
        UUID chargeId = UUID.randomUUID();
        UUID refundId = UUID.randomUUID();
        assertEquals(payments.charge(charge, chargeId), payments.charge(charge, chargeId));
        assertEquals(payments.refund(refund, refundId), payments.refund(refund, refundId));
        assertThrows(BookingException.class, () -> payments.refund(refund, chargeId));
        assertThrows(BookingException.class, () -> payments.charge(
                new PaymentRequest("B2", charge.amount(), charge.method()), chargeId));
        assertEquals("TXN-2", payments.charge(charge).transactionId());
        assertEquals("RFD-2", payments.refund(refund).transactionId());
    }

    private static class Gateway implements PaymentService {
        TransactionStatus status = TransactionStatus.SUCCEEDED;
        int charges;
        int refunds;

        @Override
        public PaymentReceipt charge(PaymentRequest request) {
            charges++;
            return new PaymentReceipt("C" + charges, request.bookingCode(), request.amount(),
                    request.method(), status, NOW);
        }

        @Override
        public RefundReceipt refund(RefundRequest request) {
            refunds++;
            return new RefundReceipt("R" + refunds, request.bookingCode(), request.amount(), status, NOW);
        }

        @Override
        public PaymentReceipt charge(PaymentRequest request, UUID attemptId) {
            return charge(request);
        }

        @Override
        public RefundReceipt refund(RefundRequest request, UUID attemptId) {
            return refund(request);
        }

        @Override
        public boolean hasNoPaymentEffect(UUID attemptId) {
            return false;
        }
    }

    @Test
    void failedPaymentsDoNotChangeTicketsOrInventory() throws BookingException {
        var gateway = new Gateway();
        var service = new StubBookingService(inventory, pricing, gateway, CLOCK);
        var pending = service.createBooking(bookingRequest());
        gateway.status = TransactionStatus.FAILED;
        assertEquals(BookingException.Reason.PAYMENT_FAILED, assertThrows(BookingException.class,
                () -> service.confirmBooking("B1", paymentFor(pending))).reason());
        gateway.status = TransactionStatus.SUCCEEDED;
        service.confirmBooking("B1", paymentFor(pending));
        gateway.status = TransactionStatus.FAILED;
        assertThrows(BookingException.class, () -> service.cancelBooking("B1", List.of("T2")));
        assertThrows(BookingException.class, () -> acceptCurrentChange(service, SeatCategory.NUMBERED_SEAT));
        assertEquals(798, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals(300, inventory.availability("TRIP-1").seats(SeatCategory.NUMBERED_SEAT));
        gateway.status = TransactionStatus.SUCCEEDED;
        assertEquals(new BigDecimal("163.00"), acceptCurrentChange(service, SeatCategory.NUMBERED_SEAT).totalAmount());
        assertEquals(299, inventory.availability("TRIP-1").seats(SeatCategory.NUMBERED_SEAT));
        acceptCurrentChange(service, SeatCategory.NUMBERED_SEAT);
        assertEquals(4, gateway.charges);
        assertEquals(new BigDecimal("153.00"), acceptCurrentChange(service, SeatCategory.DECK).totalAmount());
        assertEquals(2, gateway.refunds);
    }

    @Test
    void unavailableUpgradeDoesNotCharge() throws BookingException {
        var gateway = new Gateway();
        var service = new StubBookingService(inventory, pricing, gateway, CLOCK);
        var pending = service.createBooking(bookingRequest());
        service.confirmBooking("B1", paymentFor(pending));
        inventory.hold("TRIP-1", new InventoryRequest(
                List.of(new SeatRequest(SeatCategory.NUMBERED_SEAT, 300)), List.of()));
        assertEquals(BookingException.Reason.NO_AVAILABILITY, assertThrows(BookingException.class,
                () -> acceptCurrentChange(service, SeatCategory.NUMBERED_SEAT)).reason());
        assertEquals(1, gateway.charges);
        assertEquals(798, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
    }

    @Test
    void fractionalCentsAreNeverSilentlyRounded() {
        assertThrows(IllegalArgumentException.class,
                () -> new PaymentRequest("B", new BigDecimal("0.001"), PaymentMethodType.CARD));
        assertThrows(IllegalArgumentException.class,
                () -> new RefundRequest("B", new BigDecimal("0.001"), "return"));
    }

    @Test
    void pendingChargeAndRefundBlockDuplicateSubmission() throws BookingException {
        var gateway = new Gateway();
        var service = new StubBookingService(inventory, pricing, gateway, CLOCK);
        var first = service.createBooking(bookingRequest());
        var second = service.createBooking(bookingRequest());
        service.confirmBooking("B1", paymentFor(first));
        gateway.status = TransactionStatus.PENDING;
        for (int i = 0; i < 2; i++) {
            assertEquals(BookingException.Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                    () -> service.confirmBooking("B2", paymentFor(second))).reason());
            assertEquals(BookingException.Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                    () -> service.cancelBooking("B1", List.of())).reason());
        }
        assertEquals(2, gateway.charges);
        assertEquals(1, gateway.refunds);
        assertEquals(796, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
    }

    @Test
    void mismatchedReceiptCannotIssueOrTriggerAnotherCharge() throws BookingException {
        var gateway = new Gateway() {
            @Override
            public PaymentReceipt charge(PaymentRequest request) {
                charges++;
                return new PaymentReceipt("C", "other", request.amount(), request.method(),
                        TransactionStatus.SUCCEEDED, NOW);
            }
        };
        var service = new StubBookingService(inventory, pricing, gateway, CLOCK);
        var entry = service.createBooking(bookingRequest());
        for (int i = 0; i < 2; i++) {
            assertEquals(BookingException.Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                    () -> service.confirmBooking("B1", paymentFor(entry))).reason());
        }
        assertEquals(1, gateway.charges);
    }

    @Test
    void categoryChangeUsesInjectedPricingAndTripContext() throws BookingException {
        var policy = (gr.tuc.tuclines.interfaces.PricingService) request -> {
            assertEquals("R-1", request.routeCode());
            assertEquals(DEPARTURE, request.departureDate());
            PriceQuote regular = pricing.quote(request);
            var fares = regular.passengers().stream().map(p -> {
                BigDecimal discount = p.seatCategory() == SeatCategory.NUMBERED_SEAT
                        ? new BigDecimal("7.00") : BigDecimal.ZERO;
                return new PriceQuote.PassengerPrice(p.fullName(), p.seatCategory(), p.fare(), discount,
                        p.portFee(), p.serviceFee(), p.finalPrice().subtract(discount));
            }).toList();
            BigDecimal discount = fares.stream().map(PriceQuote.PassengerPrice::discount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return new PriceQuote(regular.totalAmount().subtract(discount), regular.fareTotal(), discount,
                    regular.portFeeTotal(), regular.serviceFeeTotal(), fares, regular.vehicles(),
                    regular.validUntil());
        };
        var service = new StubBookingService(inventory, policy, payments, CLOCK);
        var pending = service.createBooking(bookingRequest());
        var issued = service.confirmBooking("B1", paymentFor(pending));
        assertEquals(new BigDecimal("3.00"), service.quoteCategoryChange(
                "B1", "T2", SeatCategory.NUMBERED_SEAT).amountDue());
        assertEquals(issued.totalAmount().add(new BigDecimal("3.00")), acceptCurrentChange(service, SeatCategory.NUMBERED_SEAT).totalAmount());
        assertEquals(new BigDecimal("-3.00"), service.quoteCategoryChange(
                "B1", "T2", SeatCategory.DECK).amountDue());
    }

    private static class ReconciledGateway extends Gateway {
        UUID chargeAttempt;
        UUID refundAttempt;
        UUID clearedAttempt;

        @Override
        public PaymentReceipt charge(PaymentRequest request, UUID attemptId) {
            chargeAttempt = attemptId;
            return charge(request);
        }

        @Override
        public RefundReceipt refund(RefundRequest request, UUID attemptId) {
            refundAttempt = attemptId;
            return refund(request);
        }

        @Override
        public boolean hasNoPaymentEffect(UUID attemptId) {
            return attemptId.equals(clearedAttempt);
        }
    }

    @Test
    void unknownChargeCanBeRetriedOnlyAfterTheProviderClearsIt() throws BookingException {
        var gateway = new ReconciledGateway();
        var service = new StubBookingService(inventory, pricing, gateway, CLOCK);
        var pending = service.createBooking(bookingRequest());
        gateway.status = TransactionStatus.PENDING;
        assertThrows(BookingException.class, () -> service.confirmBooking("B1", paymentFor(pending)));
        UUID originalAttempt = gateway.chargeAttempt;
        gateway.clearedAttempt = UUID.randomUUID();
        assertEquals(BookingException.Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> service.reconcilePayment("B1")).reason());
        assertEquals(1, gateway.charges);
        gateway.clearedAttempt = originalAttempt;
        gateway.status = TransactionStatus.SUCCEEDED;
        service.reconcilePayment("B1");
        assertEquals(3, service.confirmBooking("B1", paymentFor(pending)).ticketNumbers().size());
        assertEquals(2, gateway.charges);
        assertNotEquals(originalAttempt, gateway.chargeAttempt);
    }

    @Test
    void unresolvedRefundDoesNotReleaseSeatsAndCanBeReconciled() throws BookingException {
        var gateway = new ReconciledGateway();
        var service = new StubBookingService(inventory, pricing, gateway, CLOCK);
        var pending = service.createBooking(bookingRequest());
        service.confirmBooking("B1", paymentFor(pending));
        gateway.status = TransactionStatus.PENDING;
        assertEquals(BookingException.Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> service.cancelBooking("B1", List.of())).reason());
        assertEquals(798, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
        assertThrows(BookingException.class, () -> service.reconcilePayment("B1"));
        assertEquals(1, gateway.refunds);
        gateway.clearedAttempt = gateway.refundAttempt;
        gateway.status = TransactionStatus.SUCCEEDED;
        service.reconcilePayment("B1");
        assertEquals(new BigDecimal("137.70"), service.cancelBooking("B1", List.of()).refundAmount());
        assertEquals(800, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
    }

    @Test
    void latePaymentReceiptCannotIssueTickets() throws BookingException {
        var gateway = new Gateway() {
            @Override
            public PaymentReceipt charge(PaymentRequest request) {
                charges++;
                return new PaymentReceipt("C", request.bookingCode(), request.amount(), request.method(),
                        TransactionStatus.SUCCEEDED, NOW.plusMinutes(5).plusNanos(1));
            }
        };
        var service = new StubBookingService(inventory, pricing, gateway, CLOCK);
        var pending = service.createBooking(bookingRequest());
        assertEquals(BookingException.Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                () -> service.confirmBooking("B1", paymentFor(pending))).reason());
        assertEquals(BookingException.Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                () -> service.cancelBooking("B1", List.of())).reason());
        assertEquals(1, gateway.charges);
    }

    @Test
    void alreadyExpiredQuoteCannotHoldCapacity() throws BookingException {
        var earlier = Clock.offset(CLOCK, java.time.Duration.ofMinutes(-6));
        var service = new StubBookingService(inventory, new StubPricingService(earlier), payments, CLOCK);
        assertEquals(BookingException.Reason.HOLD_EXPIRED, assertThrows(BookingException.class,
                () -> service.createBooking(bookingRequest())).reason());
        assertEquals(800, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
    }

    @Test
    void expiredPendingBookingCanBeCancelledAfterInventoryCleanup() throws BookingException {
        var clock = new TestClock();
        var seats = new StubInventoryService(clock);
        var service = new StubBookingService(seats, new StubPricingService(clock), payments, clock);
        var pending = service.createBooking(bookingRequest());
        clock.time = clock.time.plusSeconds(301);
        assertEquals(800, seats.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals(new BigDecimal("0.00"), service.cancelBooking("B1", List.of()).refundAmount());
        assertEquals(BookingException.Reason.BOOKING_NOT_FOUND, assertThrows(BookingException.class,
                () -> service.confirmBooking("B1", paymentFor(pending))).reason());
    }

    @Test
    void capacityIsReleasedWhenTheEarlierPriceLockExpires() throws BookingException {
        var clock = new TestClock();
        var seats = new StubInventoryService(clock);
        var earlier = Clock.offset(clock, java.time.Duration.ofSeconds(-5));
        var service = new StubBookingService(seats, new StubPricingService(earlier), payments, clock);
        var pending = service.createBooking(bookingRequest());
        assertEquals(pending.quote().validUntil(), pending.hold().expiresAt());
        clock.time = clock.time.plusSeconds(295);
        assertEquals(798, seats.availability("TRIP-1").seats(SeatCategory.DECK));
        clock.time = clock.time.plusNanos(1);
        assertEquals(800, seats.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals(BookingException.Reason.HOLD_EXPIRED, assertThrows(BookingException.class,
                () -> service.confirmBooking("B1", paymentFor(pending))).reason());
    }

    @Test
    void splittingCancellationDoesNotIncreaseTheRefund() throws BookingException {
        var fare = new BigDecimal("0.05");
        var pricingPolicy = (gr.tuc.tuclines.interfaces.PricingService) request -> {
            var lines = request.passengers().stream()
                    .map(p -> new PriceQuote.PassengerPrice(p.fullName(), p.seatCategory(), fare,
                            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, fare))
                    .toList();
            var total = fare.multiply(BigDecimal.valueOf(lines.size()));
            return new PriceQuote(total, total, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    lines, List.of(), NOW.plusMinutes(5));
        };
        var service = new StubBookingService(inventory, pricingPolicy, payments, CLOCK);
        var request = new BookingRequest("TRIP-1", "R-1", DEPARTURE, "customer1",
                List.of(passenger("Μαρία"), passenger("Νίκος")), List.of(), null);
        var booking = service.createBooking(request);
        var initial = service.confirmBooking(booking.bookingCode(), paymentFor(booking));
        var first = service.cancelBooking(booking.bookingCode(), List.of(initial.ticketNumbers().get(0)));
        var last = service.cancelBooking(booking.bookingCode(), List.of());
        assertEquals(new BigDecimal("0.09"), first.refundAmount().add(last.refundAmount()));
        assertEquals(800, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
    }

    @Test
    void categoryChangeCannotChargeForAQuoteWithTheWrongCategory() throws BookingException {
        var policy = (gr.tuc.tuclines.interfaces.PricingService) request -> {
            PriceQuote regular = pricing.quote(request);
            if (request.passengers().size() != 1) {
                return regular;
            }
            var line = regular.passengers().get(0);
            var wrong = new PriceQuote.PassengerPrice(line.fullName(), SeatCategory.DECK, line.fare(),
                    line.discount(), line.portFee(), line.serviceFee(), line.finalPrice());
            return new PriceQuote(regular.totalAmount(), regular.fareTotal(), regular.discountTotal(),
                    regular.portFeeTotal(), regular.serviceFeeTotal(), List.of(wrong), List.of(),
                    regular.validUntil());
        };
        var gateway = new Gateway();
        var service = new StubBookingService(inventory, policy, gateway, CLOCK);
        var pending = service.createBooking(bookingRequest());
        service.confirmBooking("B1", paymentFor(pending));
        assertEquals(BookingException.Reason.INVALID_REQUEST, assertThrows(BookingException.class,
                () -> acceptCurrentChange(service, SeatCategory.NUMBERED_SEAT)).reason());
        assertEquals(1, gateway.charges);
        assertEquals(798, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals(300, inventory.availability("TRIP-1").seats(SeatCategory.NUMBERED_SEAT));
    }

    private static BookingSummary acceptCurrentChange(StubBookingService service, SeatCategory category)
            throws BookingException {
        return service.changeCategory(service.quoteCategoryChange("B1", "T2", category));
    }

    @Test
    void categoryChangeSubtractsPaidPriceAndRequiresApprovalOfTheNewDifference() throws BookingException {
        var deckFare = new java.util.concurrent.atomic.AtomicInteger(1000);
        var numberedFare = new java.util.concurrent.atomic.AtomicInteger(1300);
        var policy = (gr.tuc.tuclines.interfaces.PricingService) request -> {
            var passenger = request.passengers().get(0);
            int cents = passenger.seatCategory() == SeatCategory.DECK ? deckFare.get() : numberedFare.get();
            BigDecimal amount = BigDecimal.valueOf(cents, 2);
            var line = new PriceQuote.PassengerPrice(passenger.fullName(), passenger.seatCategory(), amount,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, amount);
            return new PriceQuote(amount, amount, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    List.of(line), List.of(), NOW.plusMinutes(5));
        };
        var gateway = new Gateway();
        var service = new StubBookingService(inventory, policy, gateway, CLOCK);
        var pending = service.createBooking(new BookingRequest("TRIP-1", "R-1", DEPARTURE,
                "customer1", List.of(passenger("Μαρία")), List.of(), null));
        service.confirmBooking("B1", paymentFor(pending));
        deckFare.set(1200);
        var shown = service.quoteCategoryChange("B1", "T1", SeatCategory.NUMBERED_SEAT);
        assertEquals(new BigDecimal("3.00"), shown.amountDue());

        numberedFare.set(1500);
        assertEquals(BookingException.Reason.PRICE_CHANGED,
                assertThrows(BookingException.class, () -> service.changeCategory(shown)).reason());
        assertEquals(1, gateway.charges);
        assertEquals(799, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
        assertEquals(300, inventory.availability("TRIP-1").seats(SeatCategory.NUMBERED_SEAT));

        var accepted = service.quoteCategoryChange("B1", "T1", SeatCategory.NUMBERED_SEAT);
        assertEquals(new BigDecimal("5.00"), accepted.amountDue());
        assertEquals(new BigDecimal("15.00"), service.changeCategory(accepted).totalAmount());
        assertEquals(2, gateway.charges);
        assertEquals(BookingException.Reason.PRICE_CHANGED,
                assertThrows(BookingException.class, () -> service.changeCategory(accepted)).reason());
        assertEquals(2, gateway.charges);
    }

    @Test
    void receiptBeforeTheHoldCannotIssueTickets() throws BookingException {
        var gateway = new Gateway() {
            @Override
            public PaymentReceipt charge(PaymentRequest request) {
                charges++;
                return new PaymentReceipt("C", request.bookingCode(), request.amount(), request.method(),
                        TransactionStatus.SUCCEEDED, NOW.minusNanos(1));
            }
        };
        var service = new StubBookingService(inventory, pricing, gateway, CLOCK);
        var pending = service.createBooking(bookingRequest());
        assertEquals(BookingException.Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                () -> service.confirmBooking("B1", paymentFor(pending))).reason());
        assertEquals(BookingException.Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                () -> service.confirmBooking("B1", paymentFor(pending))).reason());
        assertEquals(1, gateway.charges);
        assertEquals(798, inventory.availability("TRIP-1").seats(SeatCategory.DECK));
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
