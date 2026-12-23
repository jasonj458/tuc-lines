package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.dao.json.JsonDAOFactory;
import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.BookingConfirmation;
import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingException.Reason;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.CancellationQuote;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.PriceDifference;
import gr.tuc.tuclines.interfaces.PriceQuote;
import gr.tuc.tuclines.interfaces.PricingRequest;
import gr.tuc.tuclines.interfaces.PricingService;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.DiscountType;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.booking.TransactionType;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.operations.SystemConfig;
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
        assertEquals(euros("80.00"), pending.quote().discountTotal());
        assertEquals(0, freeDeck());

        BookingConfirmation confirmation = pay(pending);
        assertEquals(BookingStatus.CONFIRMED, confirmation.status());
        assertEquals(10, confirmation.ticketNumbers().size());
        assertEquals(1, payments.charges);
        assertEquals(0, freeDeck());
    }

    @Test
    void droppingBelowTenRepricesOnlyAfterSuccessfulSettlement() throws BookingException {
        var ship = daos.getTripDAO().findById("T1").orElseThrow().getShip();
        ship.getSeatCapacities().stream().filter(capacity -> capacity.getSeatCategory() == SeatCategory.DECK)
                .findFirst().orElseThrow().setTotalSeats(10);
        var pending = book(Collections.nCopies(10, deck("Επιβάτης")).toArray(PassengerRequest[]::new));
        var confirmation = pay(pending);
        var booking = stored(pending.bookingCode());
        var cancelled = List.of(confirmation.ticketNumbers().get(0));
        assertEquals(euros("54.00"), service.cancellationCharge(pending.bookingCode(), cancelled));
        assertEquals(Reason.PRICE_CHANGED, assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), cancelled, BigDecimal.ZERO)).reason());
        payments.nextCharge = TransactionStatus.FAILED;

        assertEquals(Reason.PAYMENT_FAILED, assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), cancelled, euros("54.00"))).reason());
        assertEquals(euros("355.00"), booking.getTotalAmount());
        assertEquals(0, freeDeck());

        var result = service.cancelBooking(pending.bookingCode(), cancelled, euros("54.00"));
        assertEquals(0, result.refundAmount().signum());
        assertEquals(euros("54.00"), payments.lastCharge);
        var activeTotal = booking.getTickets().stream().filter(ticket -> ticket.getStatus() == TicketStatus.ACTIVE)
                .map(ticket -> ticket.getFinalPrice()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(euros("391.50"), activeTotal);
        assertEquals(1, freeDeck());
    }

    @Test
    void abandoningPendingBookingFreesTheSeatAndRemovesItFromHistory() throws BookingException {
        var pending = book(deck("Επιβάτης"));
        service.abandonPendingBooking(pending.bookingCode());

        assertEquals(3, freeDeck());
        assertEquals(List.of(), maria.getBookings());
        assertEquals(List.of(), daos.getBookingDAO().findAll());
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

    @Test
    void malformedQuoteWithExtraPassengerLineThrowsInvalidRequestWithoutLeaking() throws BookingException {
        PassengerRequest one = deck("Μαρία");
        PriceQuote twoLineQuote = new TariffPricingService(daos.getTripDAO()).quote(
                new PricingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(),
                        List.of(one, one), List.of(), null));
        BookingLifecycleService broken = new BookingLifecycleService(daos, inventory,
                req -> twoLineQuote, payments, new StandardRefundPolicy());

        BookingException e = assertThrows(BookingException.class,
                () -> broken.createBooking(new BookingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(),
                        "maria", List.of(one), List.of(), null)));
        assertEquals(Reason.INVALID_REQUEST, e.reason());
        assertEquals(3, freeDeck());
        assertTrue(daos.getBookingDAO().findAll().isEmpty());
        assertTrue(((Customer) daos.getUserDAO().findById("maria").orElseThrow()).getBookings().isEmpty());
    }

    @Test
    void malformedQuoteWithMismatchedPassengerOrTotalThrowsInvalidRequestWithoutLeaking() throws BookingException {
        PassengerRequest one = deck("Μαρία");
        PriceQuote valid = new TariffPricingService(daos.getTripDAO()).quote(
                new PricingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(),
                        List.of(one), List.of(), null));
        PriceQuote wrongTotal = new PriceQuote(valid.totalAmount().add(BigDecimal.ONE), valid.fareTotal(),
                valid.discountTotal(), valid.portFeeTotal(), valid.serviceFeeTotal(),
                valid.passengers(), valid.vehicles(), valid.validUntil());
        BookingLifecycleService broken = new BookingLifecycleService(daos, inventory,
                req -> wrongTotal, payments, new StandardRefundPolicy());

        BookingException e = assertThrows(BookingException.class,
                () -> broken.createBooking(new BookingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(),
                        "maria", List.of(one), List.of(), null)));
        assertEquals(Reason.INVALID_REQUEST, e.reason());
        assertEquals(3, freeDeck());
        assertTrue(daos.getBookingDAO().findAll().isEmpty());
        assertTrue(((Customer) daos.getUserDAO().findById("maria").orElseThrow()).getBookings().isEmpty());
    }

    @Test
    void daoFailureAfterHoldReleasesHoldAndDetachesCustomerBooking() throws BookingException {
        BookingDAO failingDao = new BookingDAO() {
            private final BookingDAO delegate = daos.getBookingDAO();

            @Override
            public void save(String id, Booking entity) {
                throw new IllegalStateException("disk full");
            }

            @Override
            public java.util.Optional<Booking> findById(String id) {
                return delegate.findById(id);
            }

            @Override
            public List<Booking> findAll() {
                return delegate.findAll();
            }

            @Override
            public void delete(String id) {
                delegate.delete(id);
            }
        };
        gr.tuc.tuclines.interfaces.DAOFactory failingFactory = new gr.tuc.tuclines.interfaces.DAOFactory() {
            @Override public gr.tuc.tuclines.interfaces.PortDAO getPortDAO() { return daos.getPortDAO(); }
            @Override public gr.tuc.tuclines.interfaces.ShipDAO getShipDAO() { return daos.getShipDAO(); }
            @Override public gr.tuc.tuclines.interfaces.RouteDAO getRouteDAO() { return daos.getRouteDAO(); }
            @Override public gr.tuc.tuclines.interfaces.TripDAO getTripDAO() { return daos.getTripDAO(); }
            @Override public BookingDAO getBookingDAO() { return failingDao; }
            @Override public gr.tuc.tuclines.interfaces.UserDAO getUserDAO() { return daos.getUserDAO(); }
            @Override public gr.tuc.tuclines.interfaces.AgencyDAO getAgencyDAO() { return daos.getAgencyDAO(); }
            @Override public gr.tuc.tuclines.interfaces.AgencyRequestDAO getAgencyRequestDAO() { return daos.getAgencyRequestDAO(); }
            @Override public gr.tuc.tuclines.interfaces.NotificationDAO getNotificationDAO() { return daos.getNotificationDAO(); }
            @Override public gr.tuc.tuclines.interfaces.PendingServiceCallDAO getPendingServiceCallDAO() { return daos.getPendingServiceCallDAO(); }
        };
        BookingLifecycleService broken = new BookingLifecycleService(failingFactory, inventory,
                new TariffPricingService(daos.getTripDAO()), payments, new StandardRefundPolicy());

        assertThrows(IllegalStateException.class,
                () -> broken.createBooking(new BookingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(),
                        "maria", List.of(deck("Μαρία")), List.of(), null)));
        assertEquals(3, freeDeck());
        assertTrue(((Customer) daos.getUserDAO().findById("maria").orElseThrow()).getBookings().isEmpty());
    }

    @Test
    void malformedCategoryChangeQuoteThrowsInvalidRequest() throws BookingException {
        TariffPricingService realPricing = new TariffPricingService(daos.getTripDAO());
        boolean[] returnMalformed = {false};
        PricingService switchingPricing = req -> {
            if (returnMalformed[0]) {
                return new PriceQuote(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, List.of(), List.of(), ServiceFixtures.NOW.plusMinutes(5));
            }
            return realPricing.quote(req);
        };
        BookingLifecycleService custom = new BookingLifecycleService(daos, inventory, switchingPricing,
                payments, new StandardRefundPolicy());
        PendingBooking pending = custom.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria", List.of(deck("Μαρία")), List.of(), null));
        custom.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));

        returnMalformed[0] = true;
        BookingException e = assertThrows(BookingException.class,
                () -> custom.quoteCategoryChange(pending.bookingCode(), "BK1-1", SeatCategory.NUMBERED_SEAT));
        assertEquals(Reason.INVALID_REQUEST, e.reason());
    }

    @Test
    void categoryChangeAfterPartialCancelDoesNotReapplyCancelledFixedCouponShare() throws BookingException {
        var promos = Map.of("MINUS20", new DiscountRule("MINUS20",
                DiscountType.PROMO_FIXED_AMOUNT, null, euros("20")));
        service = new BookingLifecycleService(daos, inventory, new TariffPricingService(daos.getTripDAO(), promos),
                payments, new StandardRefundPolicy());
        PendingBooking pending = service.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria", List.of(deck("Α"), deck("Β")), List.of(),
                "MINUS20"));
        pay(pending); // 10 € κουπόνι στον καθένα, 33.50 € τελική τιμή

        service.cancelBooking(pending.bookingCode(), List.of("BK1-2"));

        PriceDifference difference = service.quoteCategoryChange(pending.bookingCode(), "BK1-1",
                SeatCategory.NUMBERED_SEAT);
        assertEquals(euros("10.00"), difference.amountDue());

        service.changeCategory(difference);
        Booking booking = stored(pending.bookingCode());
        assertEquals(euros("10.00"), booking.getTickets().get(0).getDiscountAmount());
        assertEquals(euros("43.50"), booking.getTickets().get(0).getFinalPrice());
        assertEquals(euros("10.00"), booking.getTickets().get(1).getDiscountAmount());
    }

    @Test
    void abandonIsRefusedWhileAChargeIsUnresolved() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        payments.crashNextCharge = true;
        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class, () -> pay(pending)).reason());

        // Η χρέωση μπορεί να πέρασε: η κράτηση και οι θέσεις μένουν ως να ξεκαθαρίσει ο πάροχος.
        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                () -> service.abandonPendingBooking(pending.bookingCode())).reason());
        assertTrue(daos.getBookingDAO().findById(pending.bookingCode()).isPresent());
    }

    @Test
    void passengerCategoryChangeAfterPartialCancelDoesNotReapplyCancelledFixedCouponShare()
            throws BookingException {
        var promos = Map.of("MINUS20", new DiscountRule("MINUS20",
                DiscountType.PROMO_FIXED_AMOUNT, null, euros("20")));
        service = new BookingLifecycleService(daos, inventory, new TariffPricingService(daos.getTripDAO(), promos),
                payments, new StandardRefundPolicy());
        PendingBooking pending = service.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria", List.of(deck("Α"), deck("Β")), List.of(),
                "MINUS20"));
        pay(pending); // 10 € κουπόνι στον καθένα
        service.cancelBooking(pending.bookingCode(), List.of("BK1-2"));

        // Μετά την ακύρωση μένουν 10 € κουπόνι: δεν ξαναδίνονται και τα 20 € στον επιβάτη που μένει.
        PriceDifference difference = service.quotePassengerCategoryChange(pending.bookingCode(), "BK1-1",
                PassengerCategory.STUDENT, "STU-1");
        service.changePassengerCategory(pending.bookingCode(), "BK1-1", PassengerCategory.STUDENT, "STU-1",
                difference.amountDue());
        Booking booking = stored(pending.bookingCode());
        // 10 € φοιτητική + 10 € υπόλοιπο κουπονιού (όχι 10 + 20): ο ναύλος πέφτει από 33.50 σε 23.50 €.
        assertEquals(euros("20.00"), booking.getTickets().get(0).getDiscountAmount());
        assertEquals(euros("23.50"), booking.getTickets().get(0).getFinalPrice());
        assertEquals(euros("10.00"), booking.getTickets().get(1).getDiscountAmount());
    }

    @Test
    void categoryChangeAfterPartialCancelStillAppliesPercentagePromo() throws BookingException {
        var promos = Map.of("SUMMER10", new DiscountRule("SUMMER10",
                DiscountType.PROMO_PERCENTAGE, new BigDecimal("10"), null));
        service = new BookingLifecycleService(daos, inventory, new TariffPricingService(daos.getTripDAO(), promos),
                payments, new StandardRefundPolicy());
        PendingBooking pending = service.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria", List.of(deck("Α"), deck("Β")), List.of(),
                "SUMMER10"));
        pay(pending); // 40 - 4 + 3.50 = 39.50 € στον καθένα

        service.cancelBooking(pending.bookingCode(), List.of("BK1-2"));

        PriceDifference difference = service.quoteCategoryChange(pending.bookingCode(), "BK1-1",
                SeatCategory.NUMBERED_SEAT);
        assertEquals(euros("9.00"), difference.amountDue()); // (50 - 5) - (40 - 4) = 9.00

        service.changeCategory(difference);
        Booking booking = stored(pending.bookingCode());
        assertEquals(euros("5.00"), booking.getTickets().get(0).getDiscountAmount());
        assertEquals(euros("48.50"), booking.getTickets().get(0).getFinalPrice());
    }

    @Test
    void lateConfirmWithFailedReverseRefundStillReleasesSeatsAndSavesExpired() throws BookingException {
        gr.tuc.tuclines.interfaces.PaymentService lateClockPayments = new gr.tuc.tuclines.interfaces.PaymentService() {
            @Override
            public gr.tuc.tuclines.interfaces.PaymentReceipt charge(PaymentRequest request, java.util.UUID attemptId) {
                SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusMinutes(6));
                return new gr.tuc.tuclines.interfaces.PaymentReceipt("TXN-LATE", request.bookingCode(),
                        request.amount(), request.method(), TransactionStatus.SUCCEEDED, ServiceFixtures.NOW);
            }

            @Override
            public gr.tuc.tuclines.interfaces.RefundReceipt refund(gr.tuc.tuclines.interfaces.RefundRequest request,
                    java.util.UUID attemptId) throws BookingException {
                throw new BookingException("refund denied", Reason.PAYMENT_FAILED);
            }

            @Override
            public boolean hasNoPaymentEffect(java.util.UUID attemptId) {
                return false;
            }
        };
        BookingLifecycleService lateService = new BookingLifecycleService(daos, inventory,
                new TariffPricingService(daos.getTripDAO()), lateClockPayments, new StandardRefundPolicy());
        PendingBooking pending = lateService.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria", List.of(deck("Μαρία")), List.of(), null));

        BookingException failure = assertThrows(BookingException.class, () -> lateService.confirmBooking(
                pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD)));
        assertEquals(Reason.PAYMENT_FAILED, failure.reason());
        assertEquals(BookingStatus.EXPIRED, stored(pending.bookingCode()).getStatus());
        assertEquals(3, freeDeck());
    }

    @Test
    void droppingBelowTenPreservesLockedTicketPricesAcrossAdminTariffChanges() throws BookingException {
        var ship = daos.getTripDAO().findById("T1").orElseThrow().getShip();
        ship.getSeatCapacities().stream().filter(capacity -> capacity.getSeatCategory() == SeatCategory.DECK)
                .findFirst().orElseThrow().setTotalSeats(12);
        var group = Collections.nCopies(10, deck("Επιβάτης")).toArray(PassengerRequest[]::new);
        PendingBooking pending = book(group);
        service.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));

        Booking booking = stored(pending.bookingCode());
        var route = booking.getTrip().getRoute();
        route.putRouteTariff(new gr.tuc.tuclines.model.network.RouteTariff(
                gr.tuc.tuclines.model.network.TariffCategoryType.SEAT, "DECK",
                gr.tuc.tuclines.model.network.Season.HIGH, euros("60.00"), null));

        List<String> cancelled = List.of(booking.getTickets().get(0).getTicketNumber());
        // Το κλειδωμένο ναύλο παραμένει 40,00 € (χωρίς αναδρομική αύξηση στα 60,00 €).
        assertEquals(euros("54.00"), service.cancellationCharge(pending.bookingCode(), cancelled));
    }

    @Test
    void cancellingOneCabinOccupantCannotCancelCheckedInCabinMate() throws BookingException {
        var pending = book(ServiceFixtures.adult("Occupant A", SeatCategory.CABIN_2_BED),
                ServiceFixtures.adult("Occupant B", SeatCategory.CABIN_2_BED));
        var confirmed = pay(pending);
        var booking = stored(pending.bookingCode());
        booking.getTickets().get(1).checkIn();

        assertEquals(Reason.NOT_CANCELLABLE, assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), List.of(confirmed.ticketNumbers().get(0)))).reason());
        assertEquals(0, payments.refunds);
        assertEquals(0, inventory.availability("T1").seats(SeatCategory.CABIN_2_BED));
        assertEquals(TicketStatus.ACTIVE, booking.getTickets().get(1).getStatus());
    }

    @Test
    void cancellingOneCabinOccupantCannotLeaveCarWithoutDriver() throws BookingException {
        var pending = book(List.of(new VehicleRequest(VehicleCategory.CAR, "ABC-1234", 1)),
                ServiceFixtures.adult("Occupant A", SeatCategory.CABIN_2_BED),
                ServiceFixtures.adult("Driver B", SeatCategory.CABIN_2_BED));
        var confirmed = pay(pending);

        assertEquals(Reason.NOT_CANCELLABLE, assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), List.of(confirmed.ticketNumbers().get(0)))).reason());
        assertEquals(0, payments.refunds);
        assertEquals(BookingStatus.CONFIRMED, stored(pending.bookingCode()).getStatus());
    }

    @Test
    void unknownInitialPaymentKeepsSeatsPastDeadlineUntilReconciled() throws BookingException {
        var pending = book(deck("Passenger A"));
        payments.nextChargeTransactionId = "";
        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class, () -> pay(pending)).reason());

        SystemClock.getInstance().setTime(pending.hold().expiresAt().plusSeconds(1));
        assertEquals(2, freeDeck());
        assertEquals(List.of(), service.expireOverdueBookings());

        payments.confirmsNoEffect = true;
        service.reconcilePayment(pending.bookingCode());
        assertEquals(BookingStatus.EXPIRED, stored(pending.bookingCode()).getStatus());
        assertEquals(3, freeDeck());
    }

    @Test
    void changingSeatCategoryCountsCabinOnceAndDoesNotAllocateInfantSeat() throws BookingException {
        var pending = book(ServiceFixtures.adult("Occupant A", SeatCategory.CABIN_2_BED),
                ServiceFixtures.adult("Occupant B", SeatCategory.CABIN_2_BED), deck("Passenger C"),
                ServiceFixtures.passenger("Infant", gr.tuc.tuclines.model.booking.PassengerCategory.INFANT,
                        SeatCategory.DECK));
        var confirmed = pay(pending);
        var quote = service.quoteCategoryChange(pending.bookingCode(), confirmed.ticketNumbers().get(2),
                SeatCategory.NUMBERED_SEAT);
        service.changeCategory(quote);

        assertEquals(0, inventory.availability("T1").seats(SeatCategory.CABIN_2_BED));
        assertEquals(3, freeDeck());
        var booking = stored(pending.bookingCode());
        assertEquals(((PassengerTicket) booking.getTickets().get(0)).getSeatNumber(),
                ((PassengerTicket) booking.getTickets().get(1)).getSeatNumber());
        assertEquals(SeatCategory.NUMBERED_SEAT,
                ((PassengerTicket) booking.getTickets().get(2)).getSeatCategory());
    }

    @Test
    void cancellingLastAdultRequiresCancellingInfantToo() throws BookingException {
        var pending = book(deck("Adult"),
                ServiceFixtures.passenger("Infant", gr.tuc.tuclines.model.booking.PassengerCategory.INFANT,
                        SeatCategory.DECK));
        var confirmed = pay(pending);

        assertEquals(Reason.NOT_CANCELLABLE, assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), List.of(confirmed.ticketNumbers().get(0)))).reason());
        assertEquals(0, payments.refunds);
        service.cancelBooking(pending.bookingCode(), List.of());
        assertEquals(3, freeDeck());
    }
    @Test
    void customerWholeCabinSplitsFareConsumesOneUnitAndCancelsTogetherWhileInfantTakesNoSeat() throws BookingException {
        PendingBooking cabinBooking = book(
                ServiceFixtures.adult("Ενήλικας Α", SeatCategory.CABIN_2_BED),
                ServiceFixtures.adult("Ενήλικας Β", SeatCategory.CABIN_2_BED),
                deck("Συνοδός"),
                ServiceFixtures.passenger("Βρέφος", gr.tuc.tuclines.model.booking.PassengerCategory.INFANT,
                        SeatCategory.DECK));
        // Καμπίνα 120 €, συνοδός 40 €, βρέφος χωρίς ναύλο και τέλη 3,50 € ανά επιβάτη.
        assertEquals(euros("174.00"), cabinBooking.quote().totalAmount());
        assertEquals(0, inventory.availability("T1").seats(SeatCategory.CABIN_2_BED));
        assertEquals(2, freeDeck());

        service.confirmBooking(cabinBooking.bookingCode(),
                new PaymentRequest(cabinBooking.bookingCode(), cabinBooking.quote().totalAmount(),
                        PaymentMethodType.CARD));
        var booking = stored(cabinBooking.bookingCode());
        String firstCabinTicket = booking.getTickets().get(0).getTicketNumber();
        service.cancelBooking(cabinBooking.bookingCode(), List.of(firstCabinTicket));

        assertEquals(TicketStatus.CANCELLED, booking.getTickets().get(0).getStatus());
        assertEquals(TicketStatus.CANCELLED, booking.getTickets().get(1).getStatus());
        assertEquals(TicketStatus.ACTIVE, booking.getTickets().get(2).getStatus());
        assertEquals(TicketStatus.ACTIVE, booking.getTickets().get(3).getStatus());
        assertEquals(1, inventory.availability("T1").seats(SeatCategory.CABIN_2_BED));
        assertEquals(2, freeDeck());
    }

    @Test
    void delayOfNinetyMinutesRefundsTheFinalPriceIncludingServiceFee() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);
        daos.getTripDAO().findById("T1").orElseThrow()
                .delay(ServiceFixtures.DEPARTURE.plusMinutes(90));

        CancellationQuote quote = service.cancelBooking(pending.bookingCode(), List.of());
        assertEquals(euros("43.50"), quote.refundAmount());
        assertEquals(euros("0.00"), quote.retainedAmount());
        assertEquals(euros("43.50"), payments.lastRefund);
        assertEquals(BookingStatus.CANCELLED, stored(pending.bookingCode()).getStatus());
    }

    @Test
    void lostSuccessfulRefundIsRecoveredWithoutASecondProviderRefund() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);
        payments.loseNextRefundResponse = true;

        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                () -> service.cancelBooking(pending.bookingCode(), List.of())).reason());
        assertEquals(TicketStatus.ACTIVE, stored(pending.bookingCode()).getTickets().get(0).getStatus());
        assertEquals(1, payments.refunds);

        service.reconcilePayment(pending.bookingCode());
        Booking cancelled = stored(pending.bookingCode());
        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
        assertEquals(TicketStatus.CANCELLED, cancelled.getTickets().get(0).getStatus());
        assertEquals(1, cancelled.getPayments().stream()
                .filter(p -> p.getTransactionType() == TransactionType.REFUND).count());
        assertEquals(1, payments.refunds);
        assertEquals(3, freeDeck());
        assertTrue(service.reconcileOutstandingCharges().isEmpty());
    }

    @Test
    void periodicReconciliationCompletesALostSuccessfulRefund() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);
        payments.loseNextRefundResponse = true;
        assertThrows(BookingException.class, () -> service.cancelBooking(pending.bookingCode(), List.of()));

        var resolved = service.reconcileOutstandingCharges();
        assertEquals(List.of(pending.bookingCode()), resolved.stream().map(r -> r.bookingCode()).toList());
        assertEquals(BookingStatus.CANCELLED, stored(pending.bookingCode()).getStatus());
        assertEquals(1, payments.refunds);
    }

    @Test
    void failedNoShowPortFeeRefundRetriesAutomaticallyAndOnlyOnce() throws BookingException {
        PendingBooking pending = book(deck("Μαρία"));
        pay(pending);
        payments.rejectRefunds = true;
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(10));
        Trip trip = daos.getTripDAO().findById("T1").orElseThrow();
        trip.refreshCheckIn(new SystemConfig(5, 3, 30));
        service.synchronizeVoyageBookings(trip);
        assertEquals(TicketStatus.NO_SHOW, stored(pending.bookingCode()).getTickets().get(0).getStatus());
        assertEquals(0, payments.refunds);

        payments.rejectRefunds = false;
        service.synchronizeVoyageBookings(trip);
        assertEquals(1, payments.refunds);
        assertEquals(euros("2.00"), payments.lastRefund);
        service.synchronizeVoyageBookings(trip);
        assertEquals(1, payments.refunds);
        assertEquals(euros("2.00"), stored(pending.bookingCode()).getPayments().stream()
                .filter(p -> p.getTransactionType() == TransactionType.REFUND)
                .map(p -> p.getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void confirmedBookingWithoutRecoveryMetadataCanCancelAfterRestart(@TempDir Path dir) throws Exception {
        JsonDAOFactory firstDaos = seedJson(dir);
        BookingLifecycleService first = jsonLifecycle(firstDaos);
        PendingBooking pending = first.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria", List.of(deck("Μαρία")), List.of(), null));
        first.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));
        Path bookingsFile = dir.resolve("bookings.json");
        var root = com.google.gson.JsonParser.parseString(Files.readString(bookingsFile)).getAsJsonObject();
        root.getAsJsonObject(pending.bookingCode()).getAsJsonObject("data")
                .add("customerRecovery", com.google.gson.JsonNull.INSTANCE);
        Files.writeString(bookingsFile, root.toString());

        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        BookingLifecycleService second = jsonLifecycle(reloaded);
        Booking restored = reloaded.getBookingDAO().findById(pending.bookingCode()).orElseThrow();
        int paymentsBefore = restored.getPayments().size();
        CancellationQuote quote = second.cancelBooking(pending.bookingCode(), List.of());
        Booking cancelled = reloaded.getBookingDAO().findById(pending.bookingCode()).orElseThrow();
        assertEquals(euros("22.00"), quote.refundAmount());
        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
        assertEquals(paymentsBefore + 1, cancelled.getPayments().size());
        assertEquals(1, payments.refunds);
    }

    @Test
    void lostSuccessfulRefundCompletesAfterRestart(@TempDir Path dir) throws Exception {
        JsonDAOFactory firstDaos = seedJson(dir);
        BookingLifecycleService first = jsonLifecycle(firstDaos);
        PendingBooking pending = first.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria", List.of(deck("Μαρία")), List.of(), null));
        first.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));
        payments.loseNextRefundResponse = true;
        assertEquals(Reason.PAYMENT_UNRESOLVED, assertThrows(BookingException.class,
                () -> first.cancelBooking(pending.bookingCode(), List.of())).reason());

        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        BookingLifecycleService second = jsonLifecycle(reloaded);
        second.reconcilePayment(pending.bookingCode());
        Booking cancelled = reloaded.getBookingDAO().findById(pending.bookingCode()).orElseThrow();
        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
        assertEquals(1, payments.refunds);
        assertEquals(1, cancelled.getPayments().stream()
                .filter(p -> p.getTransactionType() == TransactionType.REFUND).count());
    }

    private JsonDAOFactory seedJson(Path dir) {
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        Route route = ServiceFixtures.route();
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE, ServiceFixtures.DEPARTURE.plusHours(9),
                route.getDefaultShip());
        daos.getPortDAO().save(route.getDeparturePort().getPortCode(), route.getDeparturePort());
        daos.getPortDAO().save(route.getArrivalPort().getPortCode(), route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save(route.getRouteCode(), route);
        daos.getTripDAO().save("T1", trip);
        daos.getUserDAO().save("maria", maria);
        return daos;
    }

    private BookingLifecycleService jsonLifecycle(JsonDAOFactory daos) {
        return new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), payments, new StandardRefundPolicy());
    }
}
