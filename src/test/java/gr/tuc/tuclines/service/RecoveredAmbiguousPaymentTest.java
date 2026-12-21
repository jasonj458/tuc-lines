package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.dao.json.JsonDAOFactory;
import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingException.Reason;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.interfaces.PaymentReceipt;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PaymentService;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.RefundReceipt;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.booking.TransactionType;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.simulation.SystemClock;

class RecoveredAmbiguousPaymentTest {

    @TempDir
    Path storage;

    private AmbiguousThenFoundPaymentService payments;

    @BeforeEach
    void setClock() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        payments = new AmbiguousThenFoundPaymentService();
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void recoveredSuccessWhileHoldValidIssuesTicketsWithoutANewCharge() throws BookingException {
        Fixture fixture = inMemoryFixture();
        PendingBooking pending = fixture.book();
        PaymentRequest request = paymentFor(pending);

        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> fixture.service.confirmBooking(pending.bookingCode(), request))
                        .reason());
        assertEquals(1, payments.chargeCalls);
        assertEquals(BookingStatus.PENDING, fixture.stored(pending.bookingCode()).getStatus());

        payments.revealSuccessfulCharge = true;
        fixture.service.reconcilePayment(pending.bookingCode());

        Booking booking = fixture.stored(pending.bookingCode());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(1, booking.getPayments().size());
        assertEquals(payments.captured.transactionId(), booking.getPayments().get(0).getTransactionId());
        assertEquals(TransactionType.CHARGE, booking.getPayments().get(0).getTransactionType());
        assertEquals(TransactionStatus.SUCCEEDED, booking.getPayments().get(0).getStatus());
        assertEquals(1, payments.chargeCalls);
        assertEquals(0, payments.reverseCalls);
        assertEquals(0, payments.refundCalls);
        assertEquals(2, fixture.freeDeck());
        assertTrue(payments.findChargeCalls >= 1);
    }

    @Test
    void recoveredLateCaptureIsReversedWithoutANewCharge() throws BookingException {
        Fixture fixture = inMemoryFixture();
        PendingBooking pending = fixture.book();
        PaymentRequest request = paymentFor(pending);

        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> fixture.service.confirmBooking(pending.bookingCode(), request))
                        .reason());
        assertEquals(List.of(), fixture.service.expireOverdueBookings());

        SystemClock.getInstance().setTime(pending.hold().expiresAt().plusSeconds(1));
        assertEquals(List.of(), fixture.service.expireOverdueBookings());
        assertEquals(BookingStatus.PENDING, fixture.stored(pending.bookingCode()).getStatus());
        assertEquals(2, fixture.freeDeck());

        payments.revealSuccessfulCharge = true;
        fixture.service.reconcilePayment(pending.bookingCode());

        Booking booking = fixture.stored(pending.bookingCode());
        assertEquals(BookingStatus.EXPIRED, booking.getStatus());
        assertEquals(1, payments.chargeCalls);
        assertEquals(1, payments.reverseCalls);
        assertEquals(payments.captured, payments.reversedReceipt);
        assertEquals(request.bookingCode(), payments.reversedRequest.bookingCode());
        assertEquals(0, request.amount().compareTo(payments.reversedRequest.amount()));
        assertEquals(3, fixture.freeDeck());
    }

    @Test
    void stillAmbiguousChargeStaysLockedWithoutANewCharge() throws BookingException {
        Fixture fixture = inMemoryFixture();
        PendingBooking pending = fixture.book();
        PaymentRequest request = paymentFor(pending);

        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> fixture.service.confirmBooking(pending.bookingCode(), request))
                        .reason());

        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> fixture.service.reconcilePayment(pending.bookingCode()))
                        .reason());
        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> fixture.service.confirmBooking(pending.bookingCode(), request))
                        .reason());
        assertEquals(BookingStatus.PENDING, fixture.stored(pending.bookingCode()).getStatus());
        assertEquals(1, payments.chargeCalls);
        assertEquals(0, payments.reverseCalls);
        assertEquals(2, fixture.freeDeck());
    }

    @Test
    void restartThenRecoveredSuccessWhileHoldValidIssuesTicketsWithoutANewCharge() throws BookingException {
        JsonDAOFactory firstDaos = seedJson(storage);
        Fixture first = fixture(firstDaos);
        PendingBooking pending = first.book();
        PaymentRequest request = paymentFor(pending);

        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> first.service.confirmBooking(pending.bookingCode(), request))
                        .reason());
        assertEquals(1, payments.chargeCalls);

        Fixture restarted = fixture(new JsonDAOFactory(storage));
        assertEquals(BookingStatus.PENDING, restarted.stored(pending.bookingCode()).getStatus());
        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> restarted.service.reconcilePayment(pending.bookingCode()))
                        .reason());
        assertEquals(1, payments.chargeCalls);

        payments.revealSuccessfulCharge = true;
        restarted.service.reconcilePayment(pending.bookingCode());

        Booking booking = restarted.stored(pending.bookingCode());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(payments.captured.transactionId(), booking.getPayments().get(0).getTransactionId());
        assertEquals(1, payments.chargeCalls);
        assertEquals(0, payments.reverseCalls);
        assertEquals(2, restarted.freeDeck());
    }

    @Test
    void restartThenLateCaptureIsReversedWithoutANewCharge() throws BookingException {
        JsonDAOFactory firstDaos = seedJson(storage);
        Fixture first = fixture(firstDaos);
        PendingBooking pending = first.book();
        PaymentRequest request = paymentFor(pending);

        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> first.service.confirmBooking(pending.bookingCode(), request))
                        .reason());

        SystemClock.getInstance().setTime(pending.hold().expiresAt().plusSeconds(1));
        Fixture restarted = fixture(new JsonDAOFactory(storage));
        assertEquals(BookingStatus.PENDING, restarted.stored(pending.bookingCode()).getStatus());
        assertEquals(2, restarted.freeDeck());

        payments.revealSuccessfulCharge = true;
        restarted.service.reconcilePayment(pending.bookingCode());

        assertEquals(BookingStatus.EXPIRED, restarted.stored(pending.bookingCode()).getStatus());
        assertEquals(1, payments.chargeCalls);
        assertEquals(1, payments.reverseCalls);
        assertEquals(payments.captured.transactionId(), payments.reversedReceipt.transactionId());
        assertEquals(3, restarted.freeDeck());
    }

    @Test
    void reversalResponseLossRetriesTheSameRefundAfterRestart() throws BookingException {
        Fixture first = fixture(seedJson(storage));
        PendingBooking pending = first.book();
        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                () -> first.service.confirmBooking(pending.bookingCode(), paymentFor(pending))).reason());
        SystemClock.getInstance().setTime(pending.hold().expiresAt().plusSeconds(1));
        payments.revealSuccessfulCharge = true;
        payments.loseReversalResponse = true;

        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                () -> first.service.reconcilePayment(pending.bookingCode())).reason());
        assertEquals(2, first.freeDeck());
        var firstReversalId = payments.reversalAttemptId;

        payments.revealSuccessfulCharge = false;
        Fixture restarted = fixture(new JsonDAOFactory(storage));
        restarted.service.reconcilePayment(pending.bookingCode());
        var finished = restarted.stored(pending.bookingCode());
        assertEquals(firstReversalId, payments.reversalAttemptId);
        assertEquals(2, payments.reverseCalls);
        assertEquals(1, payments.reversals.size());
        assertEquals(1, payments.chargeCalls);
        assertEquals(BookingStatus.EXPIRED, finished.getStatus());
        assertEquals(List.of(TransactionType.CHARGE, TransactionType.REFUND),
                finished.getPayments().stream().map(p -> p.getTransactionType()).toList());
        assertEquals(finished.getPayments().get(0), finished.getPayments().get(1).getReverses());
        assertEquals(3, restarted.freeDeck());
    }

    @Test
    void periodicReconciliationIssuesTicketsWhenProviderRevealsCapture() throws BookingException {
        Fixture fixture = inMemoryFixture();
        PendingBooking pending = fixture.book();
        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                () -> fixture.service.confirmBooking(pending.bookingCode(), paymentFor(pending))).reason());
        assertTrue(fixture.service.reconcileOutstandingCharges().isEmpty());

        payments.revealSuccessfulCharge = true;
        var settled = fixture.service.reconcileOutstandingCharges();

        assertEquals(List.of(pending.bookingCode()), settled.stream().map(result -> result.bookingCode()).toList());
        assertEquals(BookingStatus.CONFIRMED, settled.get(0).confirmation().orElseThrow().status());
        assertEquals(1, payments.chargeCalls);
        assertTrue(fixture.service.reconcileOutstandingCharges().isEmpty());
    }

    private Fixture inMemoryFixture() {
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        daos.getUserDAO().save("maria", maria());
        return fixture(daos);
    }

    private JsonDAOFactory seedJson(Path folder) {
        JsonDAOFactory daos = new JsonDAOFactory(folder);
        Route route = ServiceFixtures.route();
        daos.getPortDAO().save(route.getDeparturePort().getPortCode(), route.getDeparturePort());
        daos.getPortDAO().save(route.getArrivalPort().getPortCode(), route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save(route.getRouteCode(), route);
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE, ServiceFixtures.DEPARTURE.plusHours(9),
                route.getDefaultShip());
        daos.getTripDAO().save("T1", trip);
        daos.getUserDAO().save("maria", maria());
        return daos;
    }

    private Fixture fixture(DAOFactory daos) {
        TripInventoryService inventory = new TripInventoryService(daos.getTripDAO());
        BookingLifecycleService service = new BookingLifecycleService(daos, inventory,
                new TariffPricingService(daos.getTripDAO()), payments, new StandardRefundPolicy());
        return new Fixture(daos, inventory, service);
    }

    private static Customer maria() {
        return new Customer("maria", "secret", "Μαρία Παπαδάκη", null, null, null, null);
    }

    private static PaymentRequest paymentFor(PendingBooking pending) {
        return new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD);
    }

    private record Fixture(DAOFactory daos, TripInventoryService inventory, BookingLifecycleService service) {
        PendingBooking book() throws BookingException {
            return service.createBooking(new BookingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(),
                    "maria", List.of(ServiceFixtures.adult("Μαρία", SeatCategory.DECK)), List.of(), null));
        }

        Booking stored(String code) {
            return daos.getBookingDAO().findById(code).orElseThrow();
        }

        int freeDeck() throws BookingException {
            return inventory.availability("T1").seats(SeatCategory.DECK);
        }
    }

    /**
     * Mock πάροχος: η πρώτη χρέωση μένει αβέβαιη, ενώ η κράτηση έχει ήδη γίνει στον πάροχο.
     * Αργότερα το {@code findCharge} επιστρέφει την επιτυχημένη απόδειξη.
     */
    private static final class AmbiguousThenFoundPaymentService implements PaymentService {
        int chargeCalls;
        int refundCalls;
        int reverseCalls;
        int findChargeCalls;
        boolean revealSuccessfulCharge;
        boolean loseReversalResponse;
        UUID reversalAttemptId;
        final java.util.Map<UUID, RefundReceipt> reversals = new java.util.HashMap<>();
        UUID chargeAttemptId;
        PaymentRequest chargeRequest;
        PaymentReceipt captured;
        PaymentRequest reversedRequest;
        PaymentReceipt reversedReceipt;

        @Override
        public PaymentReceipt charge(PaymentRequest request, UUID attemptId) {
            chargeCalls++;
            chargeAttemptId = attemptId;
            chargeRequest = request;
            captured = new PaymentReceipt("TXN-CAPTURED-" + attemptId, request.bookingCode(), request.amount(),
                    request.method(), TransactionStatus.SUCCEEDED, SystemClock.getInstance().now());
            throw new IllegalStateException("timeout after capture");
        }

        @Override
        public boolean supportsChargeLookup() {
            return true;
        }

        @Override
        public Optional<PaymentReceipt> findCharge(PaymentRequest request, UUID attemptId) {
            findChargeCalls++;
            if (!revealSuccessfulCharge || captured == null || !attemptId.equals(chargeAttemptId)) {
                return Optional.empty();
            }
            if (!request.bookingCode().equals(chargeRequest.bookingCode())
                    || request.amount().compareTo(chargeRequest.amount()) != 0
                    || request.method() != chargeRequest.method()) {
                return Optional.empty();
            }
            return Optional.of(captured);
        }

        @Override
        public RefundReceipt reverseRecoveredCharge(PaymentRequest request, PaymentReceipt receipt, UUID attemptId)
                throws BookingException {
            reverseCalls++;
            reversedRequest = request;
            reversedReceipt = receipt;
            reversalAttemptId = attemptId;
            var refund = reversals.computeIfAbsent(attemptId, id -> new RefundReceipt("REV-" + id,
                    request.bookingCode(), receipt.amount(), TransactionStatus.SUCCEEDED, SystemClock.getInstance().now()));
            if (loseReversalResponse) {
                loseReversalResponse = false;
                throw new BookingException("Response lost after refund", Reason.PAYMENT_UNRESOLVED);
            }
            return refund;
        }

        @Override
        public RefundReceipt refund(RefundRequest request, UUID attemptId) {
            refundCalls++;
            return new RefundReceipt("RFD-" + attemptId, request.bookingCode(), request.amount(),
                    TransactionStatus.SUCCEEDED, SystemClock.getInstance().now());
        }

        @Override
        public boolean hasNoPaymentEffect(UUID attemptId) {
            return false;
        }
    }
}
