package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.BookingConfirmation;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingException.Reason;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.CancellationQuote;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.PriceDifference;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.DiscountType;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.simulation.SystemClock;

class BookingLifecycleServiceTest {

    private InMemoryDAOFactory daos;
    private TripInventoryService inventory;
    private ScriptedPaymentService payments;
    private BookingLifecycleService service;
    private Customer maria;

    @BeforeEach
    void setUp() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        daos = ServiceFixtures.daos();
        maria = new Customer("maria", "secret", "Μαρία Παπαδάκη", null, null, null, null);
        daos.getUserDAO().save("maria", maria);
        inventory = new TripInventoryService(daos.getTripDAO());
        payments = new ScriptedPaymentService();
        service = new BookingLifecycleService(daos, inventory, new TariffPricingService(daos.getTripDAO()),
                payments, new StandardRefundPolicy());
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    // ---------------- βοηθητικά ----------------

    private PendingBooking book(List<VehicleRequest> vehicles, PassengerRequest... passengers)
            throws BookingException {
        return service.createBooking(new BookingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(),
                "maria", List.of(passengers), vehicles, null));
    }

    private PendingBooking book(PassengerRequest... passengers) throws BookingException {
        return book(List.of(), passengers);
    }

    private BookingConfirmation pay(PendingBooking pending) throws BookingException {
        return service.confirmBooking(pending.bookingCode(), new PaymentRequest(pending.bookingCode(),
                pending.quote().totalAmount(), PaymentMethodType.CARD));
    }

    private Booking stored(String code) {
        return daos.getBookingDAO().findById(code).orElseThrow();
    }

    private int freeDeck() throws BookingException {
        return inventory.availability("T1").seats(SeatCategory.DECK);
    }

    private static PassengerRequest deck(String name) {
        return ServiceFixtures.adult(name, SeatCategory.DECK);
    }

    private static BigDecimal euros(String amount) {
        return new BigDecimal(amount);
    }

    // ---------------- δημιουργία, πληρωμή, λήξη ----------------

    @Test
    void createHoldsSeatsAndLocksThePrice() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"), deck("Νίκος"));

        Booking booking = stored(pending.bookingCode());
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals(euros("87.00"), booking.getTotalAmount());        // 2 x 43,50
        assertEquals(euros("87.00"), pending.quote().totalAmount());
        assertEquals(2, booking.getTickets().size());
        assertEquals(List.of(booking), maria.getBookings());
        assertEquals(1, freeDeck());
    }

    @Test
    void paymentIssuesTheTickets() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"), deck("Νίκος"));
        BookingConfirmation confirmation = pay(pending);

        assertEquals(BookingStatus.CONFIRMED, confirmation.status());
        assertEquals(List.of("BK1-1", "BK1-2"), confirmation.ticketNumbers());
        Booking booking = stored(pending.bookingCode());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(TransactionStatus.SUCCEEDED, booking.getPayments().get(0).getStatus());

        // Οι εκδομένες θέσεις δεν λήγουν.
        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusHours(2));
        assertEquals(List.of(), service.expireOverdueBookings());
        assertEquals(1, freeDeck());
        assertThrows(BookingException.class, () -> pay(pending));       // όχι δεύτερη έκδοση
    }

    @Test
    void failedPaymentKeepsTheBookingPendingWithItsSeats() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"), deck("Νίκος"));
        payments.nextCharge = TransactionStatus.FAILED;

        BookingException e = assertThrows(BookingException.class, () -> pay(pending));
        assertEquals(Reason.PAYMENT_FAILED, e.reason());
        Booking booking = stored(pending.bookingCode());
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals(TransactionStatus.FAILED, booking.getPayments().get(0).getStatus());
        assertEquals(1, freeDeck());                                    // οι θέσεις κρατιούνται ακόμη

        pay(pending);                                                    // ο πελάτης ξαναδοκιμάζει
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(1, payments.charges);
    }

    @Test
    void unpaidBookingExpiresWithTheSharedClockAndFreesItsSeats() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"), deck("Νίκος"));
        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusMinutes(6));

        assertEquals(List.of(pending.bookingCode()), service.expireOverdueBookings());
        assertEquals(BookingStatus.EXPIRED, stored(pending.bookingCode()).getStatus());
        assertEquals(3, freeDeck());
        BookingException e = assertThrows(BookingException.class, () -> pay(pending));
        assertEquals(Reason.HOLD_EXPIRED, e.reason());
        assertEquals(0, payments.charges);                               // καμία χρέωση
    }

    @Test
    void paymentAfterExpiryIsRejectedEvenWithoutTheTimer() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusMinutes(5).plusSeconds(1));

        BookingException e = assertThrows(BookingException.class, () -> pay(pending));
        assertEquals(Reason.HOLD_EXPIRED, e.reason());
        assertEquals(BookingStatus.EXPIRED, stored(pending.bookingCode()).getStatus());
        assertEquals(3, freeDeck());
    }

    @Test
    void noRoomLeavesNoBookingBehind() throws BookingException {
        book(deck("Α"), deck("Β"), deck("Γ"));
        BookingException e = assertThrows(BookingException.class, () -> book(deck("Δ")));

        assertEquals(Reason.NO_AVAILABILITY, e.reason());
        assertEquals(1, daos.getBookingDAO().findAll().size());
        assertEquals(1, maria.getBookings().size());
    }

    @Test
    void groupOfTenCanHoldSeatsAndIssueTicketsThroughTheSameFlow() throws BookingException {
        var ship = daos.getTripDAO().findById("T1").orElseThrow().getShip();
        ship.getSeatCapacities().stream()
                .filter(capacity -> capacity.getSeatCategory() == SeatCategory.DECK)
                .findFirst().orElseThrow().setTotalSeats(10);

        PendingBooking pending = book(Collections.nCopies(10, deck("Επιβάτης")).toArray(PassengerRequest[]::new));

        assertEquals(BookingStatus.PENDING, stored(pending.bookingCode()).getStatus());
        assertEquals(10, pending.quote().passengers().size());
        assertEquals(0, freeDeck());

        BookingConfirmation confirmation = pay(pending);
        assertEquals(BookingStatus.CONFIRMED, confirmation.status());
        assertEquals(10, confirmation.ticketNumbers().size());
        assertEquals(1, payments.charges);
        assertEquals(0, freeDeck());
    }

    @Test
    void groupOfTenWithInsufficientCapacityLeavesNoBookingOrHold() throws BookingException {
        var group = Collections.nCopies(10, deck("Επιβάτης")).toArray(PassengerRequest[]::new);

        BookingException failure = assertThrows(BookingException.class, () -> book(group));

        assertEquals(Reason.NO_AVAILABILITY, failure.reason());
        assertEquals(3, freeDeck());
        assertEquals(List.of(), daos.getBookingDAO().findAll());
        assertEquals(List.of(), maria.getBookings());
    }

    @Test
    void uncertainPaymentLocksTheBookingUntilReconciled() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        payments.crashNextCharge = true;

        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class, () -> pay(pending)).reason());
        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class, () -> pay(pending)).reason());
        assertThrows(BookingException.class, () -> service.reconcilePayment(pending.bookingCode()));

        payments.confirmsNoEffect = true;               // ο πάροχος: «δεν χρεώθηκε τίποτα»
        service.reconcilePayment(pending.bookingCode());
        assertEquals(BookingStatus.CONFIRMED, pay(pending).status());
    }

    // ---------------- ακύρωση ----------------

    @Test
    void partialCancelRefundsByPolicyAndFreesOneSeat() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"), deck("Νίκος"));
        pay(pending);

        // 4,5 μέρες πριν: 50% του ναύλου (20) + λιμενικό (2). Το τέλος υπηρεσίας δεν επιστρέφεται.
        CancellationQuote quote = service.cancelBooking(pending.bookingCode(), List.of("BK1-2"));
        assertEquals(euros("22.00"), quote.refundAmount());
        assertEquals(euros("21.50"), quote.retainedAmount());
        assertEquals(BookingStatus.CONFIRMED, stored(pending.bookingCode()).getStatus());
        assertEquals(2, freeDeck());
        assertEquals(1, payments.refunds);
        assertEquals(euros("22.00"), payments.lastRefund);
        assertEquals(euros("43.50"), service.renamePassenger(pending.bookingCode(), "BK1-1", "Μαρία")
                .totalAmount());                                         // σύνολο μόνο των ενεργών
    }

    @Test
    void cancellingEveryTicketCancelsTheBooking() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"), deck("Νίκος"));
        pay(pending);

        service.cancelBooking(pending.bookingCode(), List.of());
        assertEquals(BookingStatus.CANCELLED, stored(pending.bookingCode()).getStatus());
        assertEquals(3, freeDeck());
        assertEquals(1, inventory.availability("T1").vehicles(VehicleCategory.CAR));
    }

    @Test
    void driverCannotBeCancelledWithoutTheVehicle() throws BookingException {
        PendingBooking pending = book(List.of(new VehicleRequest(VehicleCategory.CAR, "ΧΝΑ1234", 0)),
                deck("Οδηγός"));
        pay(pending);

        BookingException e = assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), List.of("BK1-1")));
        assertEquals(Reason.NOT_CANCELLABLE, e.reason());
        assertEquals(0, inventory.availability("T1").vehicles(VehicleCategory.CAR));
        assertEquals(2, freeDeck());
        stored(pending.bookingCode()).getTickets()
                .forEach(t -> assertEquals(TicketStatus.ACTIVE, t.getStatus()));
        assertEquals(0, payments.refunds);
    }

    @Test
    void pendingBookingCannotBeCancelled() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        BookingException e = assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), List.of()));
        assertEquals(Reason.NOT_CANCELLABLE, e.reason());
        assertEquals(BookingStatus.PENDING, stored(pending.bookingCode()).getStatus());
        assertEquals(2, freeDeck());
    }

    // ---------------- τροποποιήσεις ----------------

    @Test
    void nameCorrectionUpToTwoCharacters() throws BookingException {
        PendingBooking pending = book(deck("Μαρια Παπαδακη"));
        pay(pending);

        service.renamePassenger(pending.bookingCode(), "BK1-1", "Μαρία Παπαδάκη");
        PassengerTicket ticket = (PassengerTicket) stored(pending.bookingCode()).getTickets().get(0);
        assertEquals("Μαρία Παπαδάκη", ticket.getFullName());

        BookingException e = assertThrows(BookingException.class,
                () -> service.renamePassenger(pending.bookingCode(), "BK1-1", "Γιώργος Παπαδάκης"));
        assertEquals(Reason.NOT_MODIFIABLE, e.reason());
        assertEquals("Μαρία Παπαδάκη", ticket.getFullName());
    }

    @Test
    void categoryChangeChargesTheDifferenceAndMovesTheSeat() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);

        PriceDifference difference = service.quoteCategoryChange(pending.bookingCode(), "BK1-1",
                SeatCategory.NUMBERED_SEAT);
        assertEquals(euros("10.00"), difference.amountDue());           // 50 αντί για 40

        var summary = service.changeCategory(difference);
        assertEquals(euros("53.50"), summary.totalAmount());
        assertEquals(2, payments.charges);
        assertEquals(euros("10.00"), payments.lastCharge);              // μόνο η διαφορά
        assertEquals(3, freeDeck());
        assertEquals(1, inventory.availability("T1").seats(SeatCategory.NUMBERED_SEAT));
    }

    @Test
    void categoryChangeNeedsANewConfirmationWhenThePriceMoved() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);

        PriceDifference stale = new PriceDifference(pending.bookingCode(), "BK1-1", SeatCategory.NUMBERED_SEAT,
                euros("5.00"));
        BookingException e = assertThrows(BookingException.class, () -> service.changeCategory(stale));
        assertEquals(Reason.PRICE_CHANGED, e.reason());
        assertEquals(1, payments.charges);                               // δεν χρεώθηκε τίποτα
        PassengerTicket ticket = (PassengerTicket) stored(pending.bookingCode()).getTickets().get(0);
        assertEquals(SeatCategory.DECK, ticket.getSeatCategory());
        assertEquals(2, freeDeck());
    }

    @Test
    void categoryChangeKeepsTheFixedCouponSharedAcrossTheBooking() throws BookingException {
        var promos = Map.of("MINUS20", new DiscountRule("MINUS20",
                DiscountType.PROMO_FIXED_AMOUNT, null, euros("20")));
        service = new BookingLifecycleService(daos, inventory, new TariffPricingService(daos.getTripDAO(), promos),
                payments, new StandardRefundPolicy());
        PendingBooking pending = service.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria", List.of(deck("Α"), deck("Β")), List.of(),
                "MINUS20"));
        pay(pending);                                   // 10 € κουπόνι στον καθένα

        // Νέοι ναύλοι 40 και 50: το κουπόνι μένει 20 € για όλη την κράτηση, οπότε η διαφορά είναι 10 €
        // (όχι 20 € κουπόνι μόνο στον Β). Μοιράζεται ξανά 8,88 / 11,12 στους δύο.
        PriceDifference difference = service.quoteCategoryChange(pending.bookingCode(), "BK1-2",
                SeatCategory.NUMBERED_SEAT);
        assertEquals(euros("10.00"), difference.amountDue());
        assertEquals(euros("77.00"), service.changeCategory(difference).totalAmount());
        Booking booking = stored(pending.bookingCode());
        assertEquals(euros("34.62"), booking.getTickets().get(0).getFinalPrice());
        assertEquals(euros("42.38"), booking.getTickets().get(1).getFinalPrice());
    }

    @Test
    void cancelledTripBlocksCustomerChanges() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);
        daos.getTripDAO().findById("T1").orElseThrow().setStatus(TripStatus.CANCELLED);

        BookingException e = assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), List.of()));
        assertEquals(Reason.NOT_CANCELLABLE, e.reason());       // η επιστροφή 100% ανήκει στη ροή ακύρωσης δρομολογίου
    }

    @Test
    void uncertainPaymentStopsTheExpiryTimer() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        payments.crashNextCharge = true;
        assertThrows(BookingException.class, () -> pay(pending));
        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusMinutes(10));

        // Η κράτηση δεν γίνεται EXPIRED πριν τον έλεγχο της συναλλαγής: ίσως ο πελάτης χρεώθηκε ήδη.
        assertEquals(List.of(), service.expireOverdueBookings());
        assertEquals(BookingStatus.PENDING, stored(pending.bookingCode()).getStatus());
    }

    @Test
    void rejectedRefundLeavesTheBookingUnchangedAndRetryable() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);
        payments.rejectNextRefund = true;

        BookingException e = assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), List.of()));
        assertEquals(Reason.PAYMENT_FAILED, e.reason());
        assertEquals(BookingStatus.CONFIRMED, stored(pending.bookingCode()).getStatus());
        assertEquals(2, freeDeck());

        service.cancelBooking(pending.bookingCode(), List.of());     // νέα προσπάθεια, χωρίς κλείδωμα
        assertEquals(BookingStatus.CANCELLED, stored(pending.bookingCode()).getStatus());
    }

    @Test
    void emptyTransactionIdOnSucceededReceiptLocksBookingUntilReconciled() throws BookingException {
        assertInvalidReceiptIdLocksBooking("");
    }

    @Test
    void whitespaceTransactionIdOnSucceededReceiptLocksBookingUntilReconciled() throws BookingException {
        assertInvalidReceiptIdLocksBooking("   ");
    }

    private void assertInvalidReceiptIdLocksBooking(String invalidId) throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        payments.nextChargeTransactionId = invalidId;

        BookingException failure = assertThrows(BookingException.class, () -> pay(pending));
        assertEquals(Reason.PAYMENT_UNRESOLVED, failure.reason());
        assertEquals(BookingStatus.PENDING, stored(pending.bookingCode()).getStatus());
        assertTrue(stored(pending.bookingCode()).getPayments().isEmpty());
        assertEquals(2, freeDeck());

        // Δεύτερη προσπάθεια παραμένει μπλοκαρισμένη χωρίς νέα χρέωση.
        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class, () -> pay(pending)).reason());
        assertEquals(1, payments.charges);

        payments.confirmsNoEffect = true;
        service.reconcilePayment(pending.bookingCode());
        BookingConfirmation confirmation = pay(pending);
        assertEquals(BookingStatus.CONFIRMED, confirmation.status());
        assertEquals(List.of(pending.bookingCode() + "-1"), confirmation.ticketNumbers());
        assertEquals(2, payments.charges);
    }

    @Test
    void pendingChargeReceiptLocksBookingUntilReconciled() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        payments.nextCharge = TransactionStatus.PENDING;

        BookingException failure = assertThrows(BookingException.class, () -> pay(pending));
        assertEquals(Reason.PAYMENT_UNRESOLVED, failure.reason());
        assertEquals(BookingStatus.PENDING, stored(pending.bookingCode()).getStatus());
        assertTrue(stored(pending.bookingCode()).getPayments().isEmpty());
        assertEquals(0, payments.charges);

        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class, () -> pay(pending)).reason());
        assertEquals(0, payments.charges);

        payments.confirmsNoEffect = true;
        service.reconcilePayment(pending.bookingCode());
        assertEquals(BookingStatus.CONFIRMED, pay(pending).status());
        assertEquals(1, payments.charges);
    }

    @Test
    void receiptPaidOneNanoBeforeHoldCreationLocksBookingUntilReconciled() throws BookingException {
        assertReceiptBeforeHoldLocksBooking(ServiceFixtures.NOW.minusNanos(1));
    }

    @Test
    void receiptPaidOneDayBeforeHoldCreationLocksBookingUntilReconciled() throws BookingException {
        assertReceiptBeforeHoldLocksBooking(ServiceFixtures.NOW.minusDays(1));
    }

    private void assertReceiptBeforeHoldLocksBooking(java.time.LocalDateTime invalidPaidAt) throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        payments.nextChargePaidAt = invalidPaidAt;

        BookingException failure = assertThrows(BookingException.class, () -> pay(pending));
        assertEquals(Reason.PAYMENT_UNRESOLVED, failure.reason());
        assertEquals(BookingStatus.PENDING, stored(pending.bookingCode()).getStatus());
        assertTrue(stored(pending.bookingCode()).getPayments().isEmpty());
        assertEquals(2, freeDeck());

        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class, () -> pay(pending)).reason());
        assertEquals(1, payments.charges);

        payments.confirmsNoEffect = true;
        service.reconcilePayment(pending.bookingCode());
        assertEquals(BookingStatus.CONFIRMED, pay(pending).status());
    }

    @Test
    void receiptPaidAfterHoldExpiryLocksBookingUntilReconciled() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        payments.nextChargePaidAt = pending.hold().expiresAt().plusNanos(1);

        BookingException failure = assertThrows(BookingException.class, () -> pay(pending));
        assertEquals(Reason.PAYMENT_UNRESOLVED, failure.reason());
        assertEquals(BookingStatus.PENDING, stored(pending.bookingCode()).getStatus());
        assertTrue(stored(pending.bookingCode()).getPayments().isEmpty());
        assertEquals(2, freeDeck());

        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class, () -> pay(pending)).reason());
        assertEquals(1, payments.charges);

        payments.confirmsNoEffect = true;
        service.reconcilePayment(pending.bookingCode());
        assertEquals(BookingStatus.CONFIRMED, pay(pending).status());
    }

    @Test
    void receiptAtExactHoldBoundariesIssuesTickets() throws BookingException {
        PendingBooking atCreation = book(deck("Μαρία"));
        payments.nextChargeTransactionId = "TXN-START";
        payments.nextChargePaidAt = atCreation.hold().createdAt();
        assertEquals(BookingStatus.CONFIRMED, pay(atCreation).status());
        var firstPayment = stored(atCreation.bookingCode()).getPayments().get(0);
        assertEquals("TXN-START", firstPayment.getTransactionId());
        assertEquals(atCreation.hold().createdAt(), firstPayment.getTimestamp());

        PendingBooking atExpiry = book(deck("Νίκος"));
        SystemClock.getInstance().setTime(atExpiry.hold().expiresAt());
        payments.nextChargeTransactionId = "TXN-END";
        payments.nextChargePaidAt = atExpiry.hold().expiresAt();
        assertEquals(BookingStatus.CONFIRMED, pay(atExpiry).status());
        var secondPayment = stored(atExpiry.bookingCode()).getPayments().get(0);
        assertEquals("TXN-END", secondPayment.getTransactionId());
        assertEquals(atExpiry.hold().expiresAt(), secondPayment.getTimestamp());
    }

    @Test
    void failedReceiptWithBlankTransactionIdStillAllowsRetry() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        payments.nextCharge = TransactionStatus.FAILED;
        payments.nextChargeTransactionId = "";

        BookingException failure = assertThrows(BookingException.class, () -> pay(pending));
        assertEquals(Reason.PAYMENT_FAILED, failure.reason());
        Booking booking = stored(pending.bookingCode());
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals(1, booking.getPayments().size());
        assertTrue(booking.getPayments().get(0).getTransactionId().startsWith("FAILED-"));

        assertEquals(BookingStatus.CONFIRMED, pay(pending).status());
        assertEquals(1, payments.charges);
    }

    @Test
    void blankTransactionIdOnUpgradeChargeLocksBookingUntilReconciled() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);

        PriceDifference upgrade = service.quoteCategoryChange(pending.bookingCode(), "BK1-1", SeatCategory.NUMBERED_SEAT);
        payments.nextChargeTransactionId = "   ";
        BookingException upgradeFailure = assertThrows(BookingException.class, () -> service.changeCategory(upgrade));
        assertEquals(Reason.PAYMENT_UNRESOLVED, upgradeFailure.reason());
        assertEquals(SeatCategory.DECK, ((PassengerTicket) stored(pending.bookingCode()).getTickets().get(0)).getSeatCategory());
        assertEquals(2, freeDeck());

        // Παραμένει κλειδωμένη χωρίς νέα χρέωση.
        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> service.changeCategory(upgrade)).reason());
        assertEquals(2, payments.charges);

        payments.confirmsNoEffect = true;
        service.reconcilePayment(pending.bookingCode());
        service.changeCategory(upgrade);
        assertEquals(SeatCategory.NUMBERED_SEAT,
                ((PassengerTicket) stored(pending.bookingCode()).getTickets().get(0)).getSeatCategory());
    }

    @Test
    void upgradeReceiptPaidBeforeBookingCreationLocksBookingUntilReconciled() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);

        PriceDifference upgrade = service.quoteCategoryChange(pending.bookingCode(), "BK1-1", SeatCategory.NUMBERED_SEAT);
        payments.nextChargePaidAt = stored(pending.bookingCode()).getCreatedAt().minusNanos(1);
        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> service.changeCategory(upgrade)).reason());
        assertEquals(SeatCategory.DECK, ((PassengerTicket) stored(pending.bookingCode()).getTickets().get(0)).getSeatCategory());
        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> service.changeCategory(upgrade)).reason());
        assertEquals(2, payments.charges);

        payments.confirmsNoEffect = true;
        service.reconcilePayment(pending.bookingCode());
        service.changeCategory(upgrade);
        assertEquals(SeatCategory.NUMBERED_SEAT,
                ((PassengerTicket) stored(pending.bookingCode()).getTickets().get(0)).getSeatCategory());
    }

    @Test
    void blankTransactionIdOnRefundLocksBookingUntilReconciled() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);

        payments.nextRefundTransactionId = "";
        BookingException refundFailure = assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), List.of()));
        assertEquals(Reason.PAYMENT_UNRESOLVED, refundFailure.reason());
        assertEquals(BookingStatus.CONFIRMED, stored(pending.bookingCode()).getStatus());
        assertEquals(2, freeDeck());

        // Παραμένει κλειδωμένη χωρίς νέα επιστροφή.
        assertEquals(Reason.PAYMENT_UNRESOLVED,
                assertThrows(BookingException.class, () -> service.cancelBooking(pending.bookingCode(), List.of())).reason());
        assertEquals(1, payments.refunds);

        payments.confirmsNoEffect = true;
        service.reconcilePayment(pending.bookingCode());
        service.cancelBooking(pending.bookingCode(), List.of());
        assertEquals(BookingStatus.CANCELLED, stored(pending.bookingCode()).getStatus());
        assertEquals(3, freeDeck());
    }
}
