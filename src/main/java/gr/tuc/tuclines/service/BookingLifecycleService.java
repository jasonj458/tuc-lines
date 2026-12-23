package gr.tuc.tuclines.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import gr.tuc.tuclines.interfaces.BookingConfirmation;
import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingException.Reason;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.BookingSummary;
import gr.tuc.tuclines.interfaces.CancellationPreview;
import gr.tuc.tuclines.interfaces.CancellationQuote;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.interfaces.Hold;
import gr.tuc.tuclines.interfaces.InventoryRequest;
import gr.tuc.tuclines.interfaces.InventoryService;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentReceipt;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PaymentService;
import gr.tuc.tuclines.interfaces.PendingServiceCallDAO;
import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.DiscountType;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.PriceDifference;
import gr.tuc.tuclines.interfaces.PriceQuote;
import gr.tuc.tuclines.interfaces.PricingRequest;
import gr.tuc.tuclines.interfaces.PricingService;
import gr.tuc.tuclines.interfaces.RefundReceipt;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.interfaces.SeatRequest;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.Payment;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.booking.TransactionType;
import gr.tuc.tuclines.model.booking.VehicleTicket;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.ExternalService;
import gr.tuc.tuclines.model.operations.PendingServiceCall;
import gr.tuc.tuclines.model.operations.ServiceCallStatus;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.model.users.User;
import gr.tuc.tuclines.policy.FullRefundPolicy;
import gr.tuc.tuclines.policy.RefundPolicy;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.service.builder.CustomerBookingBuilder;
import gr.tuc.tuclines.service.builder.PassengerData;
import gr.tuc.tuclines.service.builder.VehicleData;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Κύκλος ζωής κράτησης πελάτη (L3–L6): δημιουργία, πληρωμή/έκδοση, λήξη, ακύρωση, τροποποίηση.
 *
 * <p>Συνδέει τα κομμάτια χωρίς να τα αντιγράφει:</p>
 * <ul>
 *   <li>{@link PricingService} δίνει την τιμή και {@link InventoryService} δεσμεύει τις θέσεις.</li>
 *   <li>{@link CustomerBookingBuilder} (Builder) φτιάχνει τη σύνθετη {@link Booking} με τα εισιτήριά της.</li>
 *   <li>Οι μεταβάσεις κατάστασης γίνονται μόνο από τη {@link Booking} (state machine F2.6).</li>
 *   <li>{@link RefundPolicy} (Strategy) υπολογίζει την επιστροφή στις ακυρώσεις.</li>
 *   <li>{@link BookingDAO} αποθηκεύει τις κρατήσεις και η ώρα έρχεται από το {@link SystemClock}.</li>
 * </ul>
 *
 * <p>Κανόνας συνέπειας: κάθε αλλαγή θέσεων γίνεται με {@code inventory.settle(...)}, που αλλάζει
 * τις θέσεις μόνο αν πετύχει η χρέωση ή η επιστροφή. Έτσι η κράτηση και το απόθεμα δεν διαφωνούν.</p>
 */
public class BookingLifecycleService implements BookingService {

    /** Ό,τι χρειάζεται η υπηρεσία για μια κράτηση και δεν το κρατά η {@link Booking}. */
    private static final class Tracking {
        final Hold hold;                     // η δέσμευση θέσεων στο απόθεμα (id, createdAt, expiresAt)
        final LocalDateTime priceValidUntil; // λήξη κλειδώματος τιμής (BR-22)
        final BookingRequest request;        // το αρχικό αίτημα, για νέα τιμολόγηση σε αλλαγή κατηγορίας
        PaymentMethodType method;            // ο τρόπος πληρωής, για χρέωση διαφοράς

        Tracking(Hold hold, LocalDateTime priceValidUntil, BookingRequest request) {
            this.hold = hold;
            this.priceValidUntil = priceValidUntil;
            this.request = request;
        }
    }

    private final TripDAO trips;
    private final BookingDAO bookings;
    private final UserDAO users;
    private final PendingServiceCallDAO pendingCalls;
    private final InventoryService inventory;
    private final PricingService pricing;
    private final PaymentService payments;
    private final RefundPolicy refundPolicy;
    private final SystemConfig config;
    private final RefundPolicy tripCancellationRefund = new FullRefundPolicy();
    private java.util.function.BiConsumer<Booking, List<Ticket>> agencyNoShowHandler = (b, t) -> { };

    private record UnresolvedAttempt(UUID id, TransactionType type, BigDecimal amount,
            PaymentReceipt capturedPayment, UUID reversalId, String reason, String operation,
            List<String> ticketNumbers, String detail, Map<String, PriceQuote.PassengerPrice> prices) {
        UnresolvedAttempt {
            ticketNumbers = ticketNumbers == null ? List.of() : List.copyOf(ticketNumbers);
            prices = prices == null ? Map.of() : Map.copyOf(prices);
        }

        UnresolvedAttempt(UUID id, TransactionType type, BigDecimal amount) {
            this(id, type, amount, null, null, null, null, List.of(), null, Map.of());
        }

        UnresolvedAttempt(UUID id, TransactionType type, BigDecimal amount,
                PaymentReceipt capturedPayment, UUID reversalId) {
            this(id, type, amount, capturedPayment, reversalId, null, null, List.of(), null, Map.of());
        }
    }

    private record PendingRefund(String reason, String operation, List<String> ticketNumbers, String detail,
            Map<String, PriceQuote.PassengerPrice> prices) { }

    private static Map<String, PriceQuote.PassengerPrice> priceSnapshot(
            Map<PassengerTicket, PriceQuote.PassengerPrice> prices) {
        Map<String, PriceQuote.PassengerPrice> snapshot = new LinkedHashMap<>();
        prices.forEach((ticket, price) -> snapshot.put(ticket.getTicketNumber(), price));
        return snapshot;
    }

    private static void applyRecoveredPrices(Booking booking, UnresolvedAttempt attempt) {
        for (Ticket ticket : booking.getTickets()) {
            var price = attempt.prices().get(ticket.getTicketNumber());
            if (ticket instanceof PassengerTicket passenger && price != null) {
                passenger.setPrice(price.fare(), price.discount(), price.portFee(), price.serviceFee());
            }
        }
    }

    private static final String NOSHOW_REFUND_REASON = "Επιστροφή λιμενικών τελών (μη εμφάνιση)";

    private final Map<String, Tracking> tracking = new HashMap<>();
    // Αβέβαιη συναλλαγή: η κράτηση κλειδώνει μέχρι να ελεγχθεί στον πάροχο (reconcilePayment).
    private final Map<String, UnresolvedAttempt> unresolved = new LinkedHashMap<>();
    private PendingRefund pendingRefund;
    private int nextBookingNumber = 1;

    public BookingLifecycleService(DAOFactory daos, InventoryService inventory, PricingService pricing,
            PaymentService payments, RefundPolicy refundPolicy) {
        this(daos, inventory, pricing, payments, refundPolicy, new SystemConfig(5, 3, 30));
    }

    public BookingLifecycleService(DAOFactory daos, InventoryService inventory, PricingService pricing,
            PaymentService payments, RefundPolicy refundPolicy, SystemConfig config) {
        this.trips = daos.getTripDAO();
        this.bookings = daos.getBookingDAO();
        this.users = daos.getUserDAO();
        this.pendingCalls = daos.getPendingServiceCallDAO();
        this.inventory = Objects.requireNonNull(inventory, "inventory");
        this.pricing = Objects.requireNonNull(pricing, "pricing");
        this.payments = Objects.requireNonNull(payments, "payments");
        this.refundPolicy = Objects.requireNonNull(refundPolicy, "refundPolicy");
        this.config = config == null ? new SystemConfig(5, 3, 30) : config;
        if (inventory instanceof TripInventoryService service) {
            for (Booking booking : bookings.findAll()) {
                Optional<BookingDAO.CustomerRecovery> saved = bookings.customerRecovery(booking.getBookingCode());
                if (saved.isPresent()) {
                    recover(service, booking, saved.get());
                } else {
                    recoverLegacyCustomer(service, booking);
                }
            }
        }
    }

    public synchronized void setAgencyNoShowHandler(java.util.function.BiConsumer<Booking, List<Ticket>> handler) {
        this.agencyNoShowHandler = handler == null ? (b, t) -> { } : handler;
    }

    private void recover(TripInventoryService service, Booking booking, BookingDAO.CustomerRecovery saved) {
        String code = booking.getBookingCode();
        Hold hold = saved.hold();
        var activeInv = inventoryOf(active(booking));
        if ((booking.getStatus() == BookingStatus.PENDING || booking.getStatus() == BookingStatus.CONFIRMED)
                && activeInv.isPresent()) {
            hold = service.recover(code, hold, activeInv.get(), booking.getStatus() == BookingStatus.CONFIRMED,
                    saved.unresolvedAttempt() != null);
        }
        var info = new Tracking(hold, saved.priceValidUntil(), saved.request());
        info.method = saved.paymentMethod();
        tracking.put(code, info);
        if (saved.unresolvedAttempt() != null) {
            unresolved.put(code, new UnresolvedAttempt(saved.unresolvedAttempt(),
                    saved.unresolvedType(), saved.unresolvedAmount(), saved.capturedPayment(), saved.reversalId(),
                    saved.unresolvedReason(), saved.unresolvedOperation(), saved.unresolvedTickets(),
                    saved.unresolvedDetail(), saved.unresolvedPrices()));
            booking.setPaymentUnresolved(true);
        }
        payments.restore(booking, info.method);
    }

    /**
     * Παλιές επιβεβαιωμένες κρατήσεις χωρίς {@code customerRecovery}: ξαναδένουμε δέσμευση,
     * αίτημα και τρόπο πληρωμής από τα ήδη αποθηκευμένα εισιτήρια και τις υπάρχουσες κινήσεις.
     * Δεν δημιουργούνται νέες εγγραφές πληρωμής.
     */
    private void recoverLegacyCustomer(TripInventoryService service, Booking booking) {
        if (booking.getCustomer() == null || booking.getAgency() != null) {
            return;
        }
        if (booking.getStatus() != BookingStatus.PENDING && booking.getStatus() != BookingStatus.CONFIRMED) {
            return;
        }
        Optional<InventoryRequest> occupying = inventoryOf(booking.getStatus() == BookingStatus.CONFIRMED
                ? active(booking) : booking.getTickets());
        if (occupying.isEmpty() && booking.getStatus() == BookingStatus.CONFIRMED) {
            return;
        }
        String code = booking.getBookingCode();
        Hold template = new Hold("legacy-" + code, booking.getTrip().getTripCode(),
                booking.getCreatedAt(), booking.getExpiresAt());
        InventoryRequest request = occupying.orElseGet(() -> inventoryOf(booking.getTickets()).orElseThrow());
        Hold hold;
        try {
            hold = service.recover(code, template, request, booking.getStatus() == BookingStatus.CONFIRMED, false);
        } catch (IllegalStateException alreadyHeld) {
            return;
        }
        Tracking info = new Tracking(hold, booking.getExpiresAt(), reconstructRequest(booking));
        info.method = inferPaymentMethod(booking);
        tracking.put(code, info);
        payments.restore(booking, info.method);
    }

    private BookingRequest reconstructRequest(Booking booking) {
        List<PassengerRequest> passengers = new ArrayList<>();
        List<VehicleRequest> vehicles = new ArrayList<>();
        LocalDate departure = booking.getTrip().getOriginalDepartureDateTime().toLocalDate();
        for (Ticket ticket : booking.getTickets()) {
            if (ticket instanceof PassengerTicket passenger) {
                passengers.add(new PassengerRequest(passenger.getFullName(),
                        syntheticBirthDate(passenger.getPassengerCategory(), departure),
                        passenger.getPassengerCategory(), passenger.getSeatCategory(),
                        passenger.getDiscountDocumentNumber(), passenger.getSpecialNeeds(),
                        passenger.getIdDocument()));
            }
        }
        for (Ticket ticket : booking.getTickets()) {
            if (ticket instanceof VehicleTicket vehicle) {
                int driverIndex = 0;
                for (int i = 0; i < passengers.size(); i++) {
                    if (vehicle.getDriver().getTicketNumber().equals(booking.getTickets().get(i).getTicketNumber())) {
                        driverIndex = i;
                        break;
                    }
                }
                vehicles.add(new VehicleRequest(vehicle.getVehicleCategory(), vehicle.getLicensePlate(), driverIndex));
            }
        }
        String promo = booking.getPromoCode() == null ? null : booking.getPromoCode().getRuleId();
        return new BookingRequest(booking.getTrip().getTripCode(), booking.getTrip().getRoute().getRouteCode(),
                departure, booking.getCustomer().getUsername(), passengers, vehicles, promo);
    }

    private PaymentMethodType inferPaymentMethod(Booking booking) {
        for (Payment payment : booking.getPayments()) {
            if (payment.getTransactionType() != TransactionType.CHARGE
                    || payment.getStatus() != TransactionStatus.SUCCEEDED) {
                continue;
            }
            String gateway = payment.getGatewayName();
            if (gateway != null && gateway.equals(payments.origin(PaymentMethodType.IRIS))) {
                return PaymentMethodType.IRIS;
            }
            if (gateway != null && gateway.equals(payments.origin(PaymentMethodType.CARD))) {
                return PaymentMethodType.CARD;
            }
            if ("ErmisGate".equals(gateway)) {
                return PaymentMethodType.IRIS;
            }
            return PaymentMethodType.CARD;
        }
        return PaymentMethodType.CARD;
    }

    private void save(Booking booking) {
        String code = booking.getBookingCode();
        Tracking info = tracking.get(code);
        if (info == null) {
            bookings.save(code, booking);
        } else {
            bookings.saveCustomer(booking, recovery(info, unresolved.get(code)));
        }
    }

    private static BookingDAO.CustomerRecovery recovery(Tracking info, UnresolvedAttempt attempt) {
        return new BookingDAO.CustomerRecovery(info.request, info.hold, info.priceValidUntil, info.method,
                attempt == null ? null : attempt.id(),
                attempt == null ? null : attempt.type(),
                attempt == null ? null : attempt.amount(),
                attempt == null ? null : attempt.capturedPayment(),
                attempt == null ? null : attempt.reversalId(),
                attempt == null ? null : attempt.reason(),
                attempt == null ? null : attempt.operation(),
                attempt == null ? List.of() : attempt.ticketNumbers(),
                attempt == null ? null : attempt.detail(), attempt == null ? Map.of() : attempt.prices());
    }

    private UnresolvedAttempt pendingAttempt(UUID attempt, TransactionType type, BigDecimal amount) {
        if (type == TransactionType.REFUND && pendingRefund != null) {
            return new UnresolvedAttempt(attempt, type, amount, null, null, pendingRefund.reason(),
                    pendingRefund.operation(), pendingRefund.ticketNumbers(), pendingRefund.detail(), pendingRefund.prices());
        }
        return new UnresolvedAttempt(attempt, type, amount);
    }

    private void beforePayment(Booking booking, UUID attempt, TransactionType type, BigDecimal amount) {
        Tracking info = tracking.get(booking.getBookingCode());
        if (info != null) {
            bookings.beforePayment(booking, recovery(info, pendingAttempt(attempt, type, amount)));
        }
    }

    // ---------------- UC-01: δημιουργία (PENDING) ----------------
    // Οι τυπικές και οι ομαδικές κρατήσεις ακολουθούν τον ίδιο έλεγχο χωρητικότητας.

    @Override
    public synchronized PendingBooking createBooking(BookingRequest request) throws BookingException {
        if (request == null) {
            throw invalid("Λείπει το αίτημα κράτησης.");
        }
        boolean hasInfant = request.passengers().stream()
                .anyMatch(p -> p.category() == PassengerCategory.INFANT);
        boolean hasAdultCompanion = request.passengers().stream()
                .anyMatch(p -> p.category() != PassengerCategory.INFANT && p.category() != PassengerCategory.CHILD);
        if (hasInfant && !hasAdultCompanion) {
            throw invalid("Βρέφος χωρίς θέση δεν μπορεί να ταξιδέψει χωρίς ενήλικο συνοδό.");
        }
        Trip trip = trips.findById(request.tripCode())
                .orElseThrow(() -> invalid("Άγνωστο δρομολόγιο " + request.tripCode() + "."));
        Customer customer = findCustomer(request.customerUsername());

        // 1. Τιμή (κλειδώνει όσο διαρκεί η δέσμευση, BR-22) και έλεγχος αντιστοιχίας πριν από κάθε δέσμευση.
        PricingRequest pricingRequest = new PricingRequest(request.tripCode(), request.routeCode(),
                request.departureDate(), request.passengers(), request.vehicles(), request.promoCode());
        PriceQuote quote = pricing.quote(pricingRequest);
        validateQuote(request.passengers(), request.vehicles(), quote);

        // 2. Η κράτηση με τα εισιτήριά της (Builder) και οι τιμές της προσφοράς πριν το hold.
        String code = newBookingCode();
        Booking booking = build(code, trip, customer, request);
        try {
            applyQuotePrices(booking, quote);
        } catch (RuntimeException | Error failure) {
            customer.removeBooking(booking);
            throw failure;
        }

        // 3. Δέσμευση θέσεων· αν αποτύχει, η κράτηση αποσυνδέεται από τον πελάτη.
        Hold hold;
        try {
            // Ίδια προθεσμία για κράτηση και δέσμευση: λήγουν την ίδια στιγμή.
            hold = inventory.hold(request.tripCode(), inventoryOf(request),
                    java.time.Duration.ofMinutes(config.getReservationHoldMinutes()), booking.getExpiresAt());
        } catch (BookingException | RuntimeException | Error noRoom) {
            customer.removeBooking(booking);
            throw noRoom;
        }

        // 4. Αποθήκευση· αν αποτύχει μετά το hold, αποδεσμεύονται οι θέσεις και αποσυνδέεται ο πελάτης.
        tracking.put(code, new Tracking(hold, quote.validUntil(), request));
        try {
            save(booking);
        } catch (RuntimeException | Error failure) {
            tracking.remove(code);
            releaseOnRollback(hold, failure);
            customer.removeBooking(booking);
            throw failure;
        }
        return new PendingBooking(code, request.customerUsername(), hold, quote);
    }

    // ---------------- UC-10: πληρωμή και έκδοση (CONFIRMED) ----------------

    @Override
    public synchronized BookingConfirmation confirmBooking(String bookingCode, PaymentRequest payment)
            throws BookingException {
        Booking booking = find(bookingCode);
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new BookingException("Τα εισιτήρια έχουν ήδη εκδοθεί.", Reason.ALREADY_ISSUED);
        }
        if (expireIfOverdue(booking) || booking.getStatus() == BookingStatus.EXPIRED) {
            throw expired();
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new BookingException("Η κράτηση δεν περιμένει πληρωμή.", Reason.NOT_MODIFIABLE);
        }
        if (payment == null || !bookingCode.equals(payment.bookingCode())
                || payment.amount().compareTo(booking.getTotalAmount()) != 0) {
            throw invalid("Η πληρωμή δεν αντιστοιχεί στο ποσό της κράτησης.");
        }

        Tracking info = tracking.get(bookingCode);
        info.method = payment.method();
        try {
            // Οι θέσεις οριστικοποιούνται μόνο αν πετύχει η χρέωση. Αν αποτύχει, η κράτηση
            // μένει PENDING με τις θέσεις της και ο πελάτης ξαναδοκιμάζει (UC-10).
            inventory.settle(info.hold.holdId(), Optional.of(inventoryOf(booking)), () -> {
                Payment charge = charge(booking, payment, info);
                if (!booking.confirmPayment(charge)) {
                    var capture = new PaymentReceipt(charge.getTransactionId(), bookingCode, charge.getAmount(),
                            payment.method(), TransactionStatus.SUCCEEDED, charge.getTimestamp());
                    var reversal = new UnresolvedAttempt(UUID.fromString(charge.getBankReference()),
                            TransactionType.CHARGE, charge.getAmount(), capture, UUID.randomUUID());
                    unresolved.put(bookingCode, reversal);
                    reverseAndRecord(booking, payment, reversal);
                    unresolved.remove(bookingCode);
                    throw expired();
                }
            });
        } catch (BookingException failure) {
            if (failure.reason() == Reason.HOLD_EXPIRED) {
                booking.expireIfOverdue();
            }
            if (booking.getStatus() == BookingStatus.EXPIRED) {
                try {
                    releaseSeats(booking);
                } catch (BookingException | RuntimeException releaseFailure) {
                    failure.addSuppressed(releaseFailure);
                }
            }
            throw failure;
        }
        save(booking);
        return new BookingConfirmation(bookingCode, booking.getStatus(), ticketNumbers(booking.getTickets()),
                booking.getTotalAmount(), now());
    }

    @Override
    public synchronized PendingBooking resumePending(String bookingCode, String customer) throws BookingException {
        Booking booking = bookings.findById(bookingCode).orElse(null);
        if (booking == null || booking.getCustomer() == null
                || !booking.getCustomer().getUsername().equals(customer)) {
            throw new BookingException("Η κράτηση δεν βρέθηκε.", Reason.BOOKING_NOT_FOUND);
        }
        if (booking.getStatus() == BookingStatus.PENDING && unresolved.containsKey(bookingCode)
                && reconcileBookingPayment(bookingCode).isPresent()) {
            throw new BookingException("Η πληρωμή επιβεβαιώθηκε. Τα εισιτήρια εμφανίζονται στις κρατήσεις σου.",
                    Reason.ALREADY_ISSUED);
        }
        booking = find(bookingCode);
        if (expireIfOverdue(booking) || booking.getStatus() == BookingStatus.EXPIRED) {
            throw expired();
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new BookingException("Η κράτηση δεν περιμένει πληρωμή.", Reason.NOT_MODIFIABLE);
        }
        Tracking info = tracking.get(bookingCode);
        List<PriceQuote.PassengerPrice> passengers = new ArrayList<>();
        List<PriceQuote.VehiclePrice> vehicles = new ArrayList<>();
        BigDecimal fares = BigDecimal.ZERO;
        BigDecimal discounts = BigDecimal.ZERO;
        BigDecimal portFees = BigDecimal.ZERO;
        BigDecimal serviceFees = BigDecimal.ZERO;
        for (Ticket ticket : booking.getTickets()) {
            fares = fares.add(ticket.getFare());
            discounts = discounts.add(ticket.getDiscountAmount());
            portFees = portFees.add(ticket.getPortFee());
            serviceFees = serviceFees.add(ticket.getServiceFee());
            if (ticket instanceof PassengerTicket p) {
                passengers.add(new PriceQuote.PassengerPrice(p.getFullName(), p.getSeatCategory(), p.getFare(),
                        p.getDiscountAmount(), p.getPortFee(), p.getServiceFee(), p.getFinalPrice()));
            } else if (ticket instanceof VehicleTicket v) {
                vehicles.add(new PriceQuote.VehiclePrice(v.getVehicleCategory(), v.getLicensePlate(), v.getFare()));
            }
        }
        return new PendingBooking(bookingCode, customer, info.hold,
                new PriceQuote(booking.getTotalAmount(), fares, discounts, portFees, serviceFees,
                        passengers, vehicles, info.priceValidUntil));
    }

    // ---------------- UC-27: λήξη απλήρωτων κρατήσεων ----------------

    /**
     * Κάνει EXPIRED κάθε PENDING κράτηση που πέρασε τη λήξη της και ελευθερώνει τις θέσεις της.
     * Την καλεί η προσομοίωση ή ένας timer του GUI σε κάθε βήμα του ρολογιού.
     *
     * @return οι κωδικοί των κρατήσεων που έληξαν τώρα
     */
    public synchronized List<String> expireOverdueBookings() throws BookingException {
        List<String> expired = new ArrayList<>();
        for (String code : new ArrayList<>(tracking.keySet())) {
            Booking booking = bookings.findById(code).orElse(null);
            // Με αβέβαιη πληρωμή η κράτηση δεν λήγει: ίσως ο πελάτης χρεώθηκε ήδη.
            if (booking != null && !unresolved.containsKey(code) && expireIfOverdue(booking)) {
                expired.add(code);
            }
        }
        return expired;
    }

    /** Αποδεσμεύει προσωρινή κράτηση της οποίας ο πελάτης εγκατέλειψε τη φόρμα. */
    public synchronized void abandonPendingBooking(String bookingCode) throws BookingException {
        Booking booking = find(bookingCode);
        if (booking.getStatus() != BookingStatus.PENDING) {
            return;
        }
        if (unresolved.containsKey(bookingCode)) {
            // Η χρέωση μπορεί να έχει περάσει: η κράτηση μένει ώσπου να ελεγχθεί η πληρωμή.
            throw unresolvedError();
        }
        releaseSeats(booking);
        Customer customer = booking.getCustomer();
        bookings.delete(bookingCode);
        if (customer != null) {
            customer.removeBooking(booking);
        }
        tracking.remove(bookingCode);
    }

    // ---------------- UC-32: ακύρωση δρομολογίου ----------------

    /**
     * Πλήρης επιστροφή σε κάθε επιβεβαιωμένη κράτηση ενός ακυρωμένου δρομολογίου (BR-20).
     * Την καλεί όποιος ακυρώνει το δρομολόγιο (πολιτική καιρού ή διαχειριστής), αμέσως μετά το
     * {@code trip.cancel(...)}. Μια κράτηση που αποτυγχάνει δεν σταματά τις υπόλοιπες.
     *
     * @return οι κωδικοί των κρατήσεων που δεν επιστράφηκαν (για νέα προσπάθεια ή έλεγχο)
     */
    public synchronized List<String> refundCancelledTrip(Trip trip) {
        if (trip.getStatus() != TripStatus.CANCELLED) {
            throw new IllegalStateException("trip " + trip.getTripCode() + " is not cancelled");
        }
        List<String> failed = new ArrayList<>();
        // Από το DAO και όχι μόνο από όσες έφτιαξε αυτή η υπηρεσία (π.χ. και κρατήσεις των demo δεδομένων).
        for (Booking booking : bookings.findAll()) {
            if (booking.getTrip() != trip) {
                continue;
            }
            if (booking.getAgency() != null) {
                continue;       // κρατήσεις πρακτορείων: πίστωση στο wallet από το AgencyRequestService
            }
            if (booking.getStatus() == BookingStatus.PENDING
                    && !unresolved.containsKey(booking.getBookingCode())) {
                booking.expireOnTripCancellation();
                try {
                    releaseSeats(booking);
                } catch (BookingException ignored) {
                    save(booking);
                }
                continue;
            }
            if (booking.getStatus() != BookingStatus.CONFIRMED) {
                continue;
            }
            if (!refundSingleCancelledBooking(booking, trip)) {
                failed.add(booking.getBookingCode());
            }
        }
        return failed;
    }

    /** Επαναλαμβάνει την επιστροφή για μία κράτηση ακυρωμένου δρομολογίου. */
    public synchronized boolean retryCancelledBookingRefund(String bookingCode) {
        Booking booking = bookings.findById(bookingCode).orElse(null);
        if (booking == null || booking.getStatus() != BookingStatus.CONFIRMED
                || booking.getTrip().getStatus() != TripStatus.CANCELLED
                || booking.getAgency() != null) {
            return true;
        }
        return refundSingleCancelledBooking(booking, booking.getTrip());
    }

    private boolean refundSingleCancelledBooking(Booking booking, Trip trip) {
        String code = booking.getBookingCode();
        try {
            if (unresolved.containsKey(code)) {
                throw unresolvedError();
            }
            BigDecimal amount = BigDecimal.ZERO;
            for (Ticket ticket : booking.getTickets()) {
                if (ticket.getStatus() != TicketStatus.CANCELLED) {     // ACTIVE και NO_SHOW
                    amount = amount.add(tripCancellationRefund.refund(ticket, trip, now()));
                }
            }
            // Τα λιμενικά των NO_SHOW που επιστράφηκαν ήδη στο κλείσιμο του check-in δεν ξαναδίνονται.
            BigDecimal refundAmount = amount.subtract(refundedNoShowPortFees(booking)).max(BigDecimal.ZERO);
            InventoryService.Settlement refundAll = () -> {
                if (refundAmount.signum() > 0) {
                    pendingRefund = new PendingRefund("Ακύρωση δρομολογίου", "TRIP_CANCEL",
                            ticketNumbers(booking.getTickets()), null, Map.of());
                    try {
                        refund(booking, refundAmount, "Ακύρωση δρομολογίου");
                    } finally {
                        pendingRefund = null;
                    }
                }
            };
            Tracking tracked = tracking.get(code);
            if (tracked != null) {
                try {
                    inventory.settle(tracked.hold.holdId(), Optional.empty(), refundAll);   // ελευθερώνει και τις θέσεις
                } catch (BookingException holdGone) {
                    if (holdGone.reason() != Reason.HOLD_NOT_FOUND) {
                        throw holdGone;
                    }
                    refundAll.run();
                }
            } else {
                refundAll.run();            // χωρίς δέσμευση στο απόθεμα: μόνο η επιστροφή
            }
            booking.tripCancelled();
            save(booking);
            markNoShowRefundSucceeded(code);    // η πλήρης επιστροφή καλύπτει και τυχόν εκκρεμή λιμενικά NO_SHOW
            return true;
        } catch (BookingException failure) {
            return false;
        }
    }

    // ---------------- UC-08: ακύρωση ----------------

    @Override
    public synchronized CancellationQuote cancelBooking(String bookingCode, List<String> ticketNumbers)
            throws BookingException {
        return applyCancellation(bookingCode, planCancellation(bookingCode, ticketNumbers));
    }

    @Override
    public synchronized BigDecimal cancellationCharge(String bookingCode, List<String> ticketNumbers)
            throws BookingException {
        return planCancellation(bookingCode, ticketNumbers).extraCharge();
    }

    @Override
    public synchronized CancellationQuote cancelBooking(String bookingCode, List<String> ticketNumbers,
            BigDecimal acceptedCharge) throws BookingException {
        var plan = planCancellation(bookingCode, ticketNumbers);
        if (acceptedCharge == null || acceptedCharge.compareTo(plan.extraCharge()) != 0) {
            throw new BookingException("Η χρέωση της ακύρωσης άλλαξε και χρειάζεται νέα επιβεβαίωση.",
                    Reason.PRICE_CHANGED);
        }
        return applyCancellation(bookingCode, plan);
    }

    @Override
    public synchronized CancellationPreview previewCancellation(String bookingCode, List<String> ticketNumbers)
            throws BookingException {
        return preview(planCancellation(bookingCode, ticketNumbers));
    }

    @Override
    public synchronized CancellationQuote cancelBooking(String bookingCode, List<String> ticketNumbers,
            CancellationPreview accepted) throws BookingException {
        CancellationPlan plan = planCancellation(bookingCode, ticketNumbers);
        if (!preview(plan).equals(accepted)) {
            throw new BookingException("Τα ποσά της ακύρωσης άλλαξαν. Δες ξανά την προεπισκόπηση.",
                    Reason.PRICE_CHANGED);
        }
        return applyCancellation(bookingCode, plan);
    }

    private static CancellationPreview preview(CancellationPlan plan) {
        return new CancellationPreview(ticketNumbers(plan.toCancel()), plan.refundAmount(),
                plan.paid().subtract(plan.refundAmount()), plan.extraCharge());
    }

    private CancellationPlan planCancellation(String bookingCode, List<String> ticketNumbers)
            throws BookingException {
        if (ticketNumbers == null) {
            throw invalid("Λείπει η λίστα εισιτηρίων.");
        }
        Booking booking = findIssued(bookingCode, Reason.NOT_CANCELLABLE);

        // Κενή λίστα = όλα τα ενεργά εισιτήρια.
        List<Ticket> toCancel = ticketNumbers.isEmpty() ? active(booking) : new ArrayList<>();
        for (String number : ticketNumbers) {
            Ticket ticket = activeTicket(booking, number);
            if (toCancel.contains(ticket)) {
                throw invalid("Το εισιτήριο " + number + " δόθηκε δύο φορές.");
            }
            toCancel.add(ticket);
        }
        // BR-32: ολόκληρη καμπίνα ακυρώνεται μαζί.
        List<Ticket> expandedCabins = new ArrayList<>();
        for (Ticket ticket : toCancel) {
            if (ticket instanceof PassengerTicket pt
                    && pt.getSeatNumber() != null && pt.getSeatNumber().startsWith("CABIN_")) {
                for (Ticket candidate : active(booking)) {
                    if (candidate instanceof PassengerTicket other
                            && pt.getSeatNumber().equals(other.getSeatNumber())
                            && !toCancel.contains(other) && !expandedCabins.contains(other)) {
                        expandedCabins.add(other);
                    }
                }
            }
        }
        toCancel.addAll(expandedCabins);
        for (Ticket ticket : toCancel) {
            if (ticket.isCheckedIn()) {
                throw new BookingException("Το εισιτήριο " + ticket.getTicketNumber()
                        + " έχει ήδη κάνει check-in και δεν μπορεί να ακυρωθεί.", Reason.NOT_CANCELLABLE);
            }
        }
        // BR-05: όχημα δεν ταξιδεύει χωρίς τον οδηγό του.
        for (Ticket ticket : active(booking)) {
            if (ticket instanceof VehicleTicket vehicle && toCancel.contains(vehicle.getDriver())
                    && !toCancel.contains(vehicle)) {
                throw new BookingException("Ακυρώστε και το όχημα " + vehicle.getLicensePlate()
                        + " του οδηγού.", Reason.NOT_CANCELLABLE);
            }
        }

        // Strategy: η πολιτική αποφασίζει πόσα επιστρέφονται για κάθε εισιτήριο.
        BigDecimal paid = BigDecimal.ZERO;
        BigDecimal refund = BigDecimal.ZERO;
        for (Ticket ticket : toCancel) {
            paid = paid.add(ticket.getFinalPrice());
            refund = refund.add(refundPolicy.refund(ticket, booking.getTrip(), now()));
        }

        List<Ticket> remaining = active(booking);
        remaining.removeAll(toCancel);
        List<PassengerTicket> passengersRemaining = remaining.stream()
                .filter(PassengerTicket.class::isInstance).map(PassengerTicket.class::cast).toList();
        boolean remainingInfant = passengersRemaining.stream()
                .anyMatch(p -> p.getPassengerCategory() == PassengerCategory.INFANT);
        boolean remainingAdult = passengersRemaining.stream()
                .anyMatch(p -> p.getPassengerCategory() != PassengerCategory.INFANT
                        && p.getPassengerCategory() != PassengerCategory.CHILD);
        if (remainingInfant && !remainingAdult) {
            throw new BookingException("Ακυρώστε και το εισιτήριο του βρέφους χωρίς συνοδό.",
                    Reason.NOT_CANCELLABLE);
        }
        long remainingPassengers = passengersRemaining.size();
        long cancelledPassengers = toCancel.stream().filter(PassengerTicket.class::isInstance).count();
        Map<PassengerTicket, PriceQuote.PassengerPrice> repriced = remainingPassengers > 0
                && remainingPassengers < 10 && remainingPassengers + cancelledPassengers >= 10
                ? lockGroupRepricing(newPrices(booking, null, null, toCancel)) : Map.of();
        BigDecimal adjustment = amountDue(repriced).max(BigDecimal.ZERO);
        if (adjustment.signum() == 0) {
            repriced = Map.of();
        }
        return new CancellationPlan(booking, toCancel, remaining, repriced, paid, adjustment,
                refund.subtract(adjustment).max(BigDecimal.ZERO), adjustment.subtract(refund).max(BigDecimal.ZERO));
    }

    /**
     * Σημαδεύει την κράτηση ως «σε αλλαγή» όσο τρέχει η ακύρωση (πληρωμή/επιστροφή), ώστε ένα παράλληλο
     * check-in να μη χτυπήσει εισιτήριο που μόλις ακυρώνεται.
     */
    private CancellationQuote applyCancellation(String bookingCode, CancellationPlan plan) throws BookingException {
        beginChange(plan.booking(), plan.toCancel());
        try {
            return applyCancellationNow(bookingCode, plan);
        } finally {
            plan.booking().endChange();
        }
    }

    private CancellationQuote applyCancellationNow(String bookingCode, CancellationPlan plan) throws BookingException {
        Booking booking = plan.booking();
        BigDecimal refundAmount = plan.refundAmount();
        BigDecimal extraCharge = plan.extraCharge();
        Tracking info = tracking.get(bookingCode);
        pendingRefund = new PendingRefund("Ακύρωση εισιτηρίων", "CANCEL", ticketNumbers(plan.toCancel()), null,
                priceSnapshot(plan.repriced()));
        try {
            inventory.settle(info.hold.holdId(), inventoryOf(plan.remaining()), () -> {
                if (extraCharge.signum() > 0) {
                    booking.addPayment(charge(booking, new PaymentRequest(bookingCode, extraCharge, info.method), null));
                }
                if (refundAmount.signum() > 0) {
                    refund(booking, refundAmount, "Ακύρωση εισιτηρίων");
                }
            });
        } finally {
            pendingRefund = null;
        }
        plan.repriced().forEach((ticket, price) -> ticket.setPrice(price.fare(), price.discount(),
                price.portFee(), price.serviceFee()));
        booking.cancelTickets(plan.toCancel());
        save(booking);
        String policy = "Επιστροφή ναύλου ανάλογα με τον χρόνο ως την αναχώρηση· λιμενικά τέλη πάντα.";
        if (plan.adjustment().signum() > 0) {
            policy += " Η ομαδική έκπτωση αφαιρέθηκε από τα εισιτήρια που διατηρούνται.";
            if (extraCharge.signum() > 0) {
                policy += " Πρόσθετη χρέωση: " + extraCharge.toPlainString() + " €.";
            }
        }
        return new CancellationQuote(bookingCode, refundAmount, plan.paid().subtract(refundAmount), policy);
    }

    /**
     * Ξεκινά αλλαγή στην κράτηση: απορρίπτεται αν κάποιο εισιτήριο έκανε ήδη check-in ή αν άλλη αλλαγή
     * είναι σε εξέλιξη. Κάθε κλήση κλείνει με {@code booking.endChange()} σε finally.
     */
    private static void beginChange(Booking booking, List<? extends Ticket> affected) throws BookingException {
        if (!booking.beginChange(affected)) {
            throw new BookingException("Το εισιτήριο έχει ήδη κάνει check-in ή η κράτηση αλλάζει αυτή τη στιγμή.",
                    Reason.NOT_MODIFIABLE);
        }
    }

    private record CancellationPlan(Booking booking, List<Ticket> toCancel, List<Ticket> remaining,
            Map<PassengerTicket, PriceQuote.PassengerPrice> repriced, BigDecimal paid, BigDecimal adjustment,
            BigDecimal refundAmount, BigDecimal extraCharge) { }

    // ---------------- UC-18: διόρθωση ονόματος ----------------

    @Override
    public synchronized BookingSummary renamePassenger(String bookingCode, String ticketNumber, String newFullName)
            throws BookingException {
        if (newFullName == null || newFullName.isBlank()) {
            throw invalid("Λείπει το νέο ονοματεπώνυμο.");
        }
        Booking booking = findIssued(bookingCode, Reason.NOT_MODIFIABLE);
        PassengerTicket ticket = passengerTicket(booking, ticketNumber);
        beginChange(booking, List.of(ticket));
        try {
            String name = newFullName.strip();
            if (charactersChanged(ticket.getFullName(), name) > 2) {
                throw new BookingException("Δωρεάν διορθώνονται έως 2 χαρακτήρες του ονόματος.",
                        Reason.NOT_MODIFIABLE);
            }
            ticket.setFullName(name);
            save(booking);
            return summary(booking);
        } finally {
            booking.endChange();
        }
    }

    // ---------------- UC-17: αλλαγή κατηγορίας θέσης ----------------

    @Override
    public synchronized PriceDifference quoteCategoryChange(String bookingCode, String ticketNumber,
            SeatCategory newCategory) throws BookingException {
        Booking booking = findIssued(bookingCode, Reason.NOT_MODIFIABLE);
        PassengerTicket ticket = passengerTicket(booking, ticketNumber);
        if (ticket.isCheckedIn()) {
            throw new BookingException("Το εισιτήριο έχει ήδη κάνει check-in και δεν μπορεί να τροποποιηθεί.",
                    Reason.NOT_MODIFIABLE);
        }
        BigDecimal due = categoryChangeDue(booking, newPrices(booking, ticket, newCategory));
        return new PriceDifference(bookingCode, ticketNumber, newCategory, due);
    }

    @Override
    public synchronized BookingSummary changeCategory(PriceDifference acceptedQuote) throws BookingException {
        if (acceptedQuote == null) {
            throw invalid("Λείπει η διαφορά τιμής που δέχτηκε ο πελάτης.");
        }
        String code = acceptedQuote.bookingCode();
        Booking booking = findIssued(code, Reason.NOT_MODIFIABLE);
        PassengerTicket ticket = passengerTicket(booking, acceptedQuote.ticketNumber());
        beginChange(booking, List.of(ticket));
        try {
            SeatCategory newCategory = acceptedQuote.requestedCategory();
            Map<PassengerTicket, PriceQuote.PassengerPrice> prices = newPrices(booking, ticket, newCategory);
            BigDecimal due = categoryChangeDue(booking, prices);
            if (due.compareTo(acceptedQuote.amountDue()) != 0) {
                throw new BookingException("Η διαφορά τιμής άλλαξε· χρειάζεται νέα επιβεβαίωση.", Reason.PRICE_CHANGED);
            }
            if (newCategory == ticket.getSeatCategory()) {
                return summary(booking);
            }

            List<Ticket> activeTickets = active(booking);
            Function<PassengerTicket, SeatCategory> categories =
                    passenger -> passenger == ticket ? newCategory : passenger.getSeatCategory();
            var cabinTags = cabinAssignments(activeTickets, categories);
            InventoryRequest after = inventoryOf(activeTickets, categories, cabinTags::get).orElseThrow();
            Tracking info = tracking.get(code);
            pendingRefund = due.signum() < 0
                    ? new PendingRefund("Αλλαγή κατηγορίας θέσης", "CATEGORY_CHANGE",
                            List.of(ticket.getTicketNumber()), newCategory.name(), priceSnapshot(prices))
                    : null;
            try {
                inventory.settle(info.hold.holdId(), Optional.of(after), () -> {
                    if (due.signum() > 0) {
                        booking.addPayment(charge(booking, new PaymentRequest(code, due, info.method), null));
                    } else if (due.signum() < 0) {
                        refund(booking, due.negate(), "Αλλαγή κατηγορίας θέσης");
                    }
                });
            } finally {
                pendingRefund = null;
            }
            // Νέες τιμές σε όλους τους ενεργούς επιβάτες (ένα κουπόνι μπορεί να μοιραστεί αλλιώς).
            ticket.setSeatCategory(newCategory);
            if (newCategory != SeatCategory.NUMBERED_SEAT && ticket.getSeatNumber() != null
                    && !ticket.getSeatNumber().startsWith("CABIN_")) {
                ticket.setSeatNumber(null);
            }
            prices.keySet().stream().filter(p -> p == ticket || cabinTags.containsKey(p)
                    || (p.getSeatNumber() != null && p.getSeatNumber().startsWith("CABIN_")))
                    .forEach(p -> p.setSeatNumber(cabinTags.get(p)));
            prices.forEach((p, price) -> p.setPrice(price.fare(), price.discount(), price.portFee(), price.serviceFee()));
            assignNumberedSeats(booking);
            booking.recalculateTotal();
            save(booking);
            return summary(booking);
        } finally {
            booking.endChange();
        }
    }

    @Override
    public synchronized PriceDifference quotePassengerCategoryChange(String bookingCode, String ticketNumber,
            PassengerCategory newCategory, String discountDocumentNumber) throws BookingException {
        if (newCategory == null) {
            throw invalid("Λείπει η νέα κατηγορία επιβάτη.");
        }
        Booking booking = findIssued(bookingCode, Reason.NOT_MODIFIABLE);
        PassengerTicket ticket = passengerTicket(booking, ticketNumber);
        if (ticket.isCheckedIn()) {
            throw new BookingException("Το εισιτήριο έχει ήδη κάνει check-in και δεν μπορεί να τροποποιηθεί.",
                    Reason.NOT_MODIFIABLE);
        }
        validatePassengerCategoryTarget(booking, ticket, newCategory);
        Map<PassengerTicket, PriceQuote.PassengerPrice> prices = newPricesForPassengerCategory(
                booking, ticket, newCategory, discountDocumentNumber);
        BigDecimal due = categoryChangeDue(booking, prices);
        return new PriceDifference(bookingCode, ticketNumber, ticket.getSeatCategory(), due);
    }

    @Override
    public synchronized BookingSummary changePassengerCategory(String bookingCode, String ticketNumber,
            PassengerCategory newCategory, String discountDocumentNumber, BigDecimal acceptedDue)
            throws BookingException {
        if (newCategory == null || acceptedDue == null) {
            throw invalid("Λείπουν τα στοιχεία αλλαγής κατηγορίας επιβάτη.");
        }
        Booking booking = findIssued(bookingCode, Reason.NOT_MODIFIABLE);
        PassengerTicket ticket = passengerTicket(booking, ticketNumber);
        beginChange(booking, List.of(ticket));
        try {
            validatePassengerCategoryTarget(booking, ticket, newCategory);
            Map<PassengerTicket, PriceQuote.PassengerPrice> prices = newPricesForPassengerCategory(
                    booking, ticket, newCategory, discountDocumentNumber);
            BigDecimal due = categoryChangeDue(booking, prices);
            if (due.compareTo(acceptedDue) != 0) {
                throw new BookingException("Η διαφορά τιμής άλλαξε· χρειάζεται νέα επιβεβαίωση.", Reason.PRICE_CHANGED);
            }
            String cleanedDoc = discountDocumentNumber == null || discountDocumentNumber.isBlank()
                    ? null : discountDocumentNumber.strip();
            List<Ticket> activeTickets = active(booking);
            Function<PassengerTicket, SeatCategory> categories = PassengerTicket::getSeatCategory;
            var cabinTags = cabinAssignmentsForPassengerChange(activeTickets, ticket, newCategory);
            InventoryRequest after = inventoryOfForPassengerChange(activeTickets, ticket, newCategory, cabinTags::get);
            Tracking info = tracking.get(bookingCode);
            pendingRefund = due.signum() < 0
                    ? new PendingRefund("Αλλαγή κατηγορίας επιβάτη", "PASSENGER_CATEGORY",
                            List.of(ticket.getTicketNumber()), newCategory.name()
                                    + "|" + (cleanedDoc == null ? "" : cleanedDoc), priceSnapshot(prices))
                    : null;
            try {
                inventory.settle(info.hold.holdId(), Optional.of(after), () -> {
                    if (due.signum() > 0) {
                        booking.addPayment(charge(booking, new PaymentRequest(bookingCode, due, info.method), null));
                    } else if (due.signum() < 0) {
                        refund(booking, due.negate(), "Αλλαγή κατηγορίας επιβάτη");
                    }
                });
            } finally {
                pendingRefund = null;
            }
            ticket.setPassengerCategory(newCategory);
            ticket.setDiscountDocumentNumber(cleanedDoc);
            if (newCategory == PassengerCategory.INFANT) {
                ticket.setSeatNumber(null);
            } else {
                cabinTags.forEach(PassengerTicket::setSeatNumber);
            }
            prices.forEach((p, price) -> p.setPrice(price.fare(), price.discount(), price.portFee(), price.serviceFee()));
            assignNumberedSeats(booking);
            booking.recalculateTotal();
            save(booking);
            return summary(booking);
        } finally {
            booking.endChange();
        }
    }

    private static void validatePassengerCategoryTarget(Booking booking, PassengerTicket target,
            PassengerCategory newCategory) throws BookingException {
        if (newCategory == PassengerCategory.CHILD || newCategory == PassengerCategory.INFANT) {
            for (Ticket t : active(booking)) {
                if (t instanceof VehicleTicket vehicle && vehicle.getDriver() == target) {
                    throw new BookingException("Ο οδηγός οχήματος δεν μπορεί να αλλάξει σε παιδί ή βρέφος.",
                            Reason.NOT_MODIFIABLE);
                }
            }
        }
        List<PassengerTicket> activePassengers = active(booking).stream()
                .filter(PassengerTicket.class::isInstance).map(PassengerTicket.class::cast).toList();
        boolean hasInfant = activePassengers.stream()
                .anyMatch(p -> (p == target ? newCategory : p.getPassengerCategory()) == PassengerCategory.INFANT);
        boolean hasAdult = activePassengers.stream()
                .anyMatch(p -> {
                    PassengerCategory cat = p == target ? newCategory : p.getPassengerCategory();
                    return cat != PassengerCategory.INFANT && cat != PassengerCategory.CHILD;
                });
        if (hasInfant && !hasAdult) {
            throw new BookingException("Βρέφος δεν μπορεί να ταξιδέψει χωρίς ενήλικο συνοδό.",
                    Reason.NOT_MODIFIABLE);
        }
    }

    /**
     * Νέες τιμές με τον {@code target} σε νέα κατηγορία επιβάτη. Χρησιμοποιεί την ίδια τιμολόγηση με την
     * αλλαγή θέσης ({@link #newPrices}), ώστε το κουπόνι να μοιράζεται σωστά και μετά από ακυρώσεις (BR-19).
     */
    private Map<PassengerTicket, PriceQuote.PassengerPrice> newPricesForPassengerCategory(Booking booking,
            PassengerTicket target, PassengerCategory newCategory, String discountDoc) throws BookingException {
        return newPrices(booking, null, null, List.of(), target, newCategory, discountDoc);
    }

    private static LocalDate syntheticBirthDate(PassengerCategory category, LocalDate departureDate) {
        return switch (category) {
            case INFANT -> departureDate.minusYears(1);
            case CHILD -> departureDate.minusYears(8);
            default -> departureDate.minusYears(30);
        };
    }

    private static Map<PassengerTicket, String> cabinAssignmentsForPassengerChange(List<Ticket> tickets,
            PassengerTicket target, PassengerCategory newCategory) {
        Map<SeatCategory, List<PassengerTicket>> byCategory = new java.util.EnumMap<>(SeatCategory.class);
        for (Ticket ticket : tickets) {
            if (ticket instanceof PassengerTicket passenger) {
                PassengerCategory cat = passenger == target ? newCategory : passenger.getPassengerCategory();
                if (cat != PassengerCategory.INFANT && TariffPricingService.cabinBerths(passenger.getSeatCategory()) > 1) {
                    byCategory.computeIfAbsent(passenger.getSeatCategory(), ignored -> new ArrayList<>()).add(passenger);
                }
            }
        }
        Map<PassengerTicket, String> tags = new LinkedHashMap<>();
        for (Map.Entry<SeatCategory, List<PassengerTicket>> entry : byCategory.entrySet()) {
            int berths = TariffPricingService.cabinBerths(entry.getKey());
            List<PassengerTicket> occupants = entry.getValue();
            int group = 1;
            for (int i = 0; i < occupants.size(); i += berths) {
                String tag = entry.getKey().name() + "#" + group++;
                for (int j = i; j < Math.min(i + berths, occupants.size()); j++) {
                    tags.put(occupants.get(j), tag);
                }
            }
        }
        return tags;
    }

    private static InventoryRequest inventoryOfForPassengerChange(List<Ticket> tickets,
            PassengerTicket target, PassengerCategory newCategory, Function<PassengerTicket, String> cabinTagOf) {
        Map<SeatCategory, Integer> counts = new LinkedHashMap<>();
        java.util.Set<String> countedCabins = new java.util.HashSet<>();
        for (Ticket t : tickets) {
            if (t instanceof PassengerTicket p) {
                PassengerCategory cat = p == target ? newCategory : p.getPassengerCategory();
                if (cat == PassengerCategory.INFANT) {
                    continue;
                }
                String cabinTag = cabinTagOf.apply(p);
                if (cabinTag != null && cabinTag.startsWith("CABIN_") && !countedCabins.add(cabinTag)) {
                    continue;
                }
                counts.merge(p.getSeatCategory(), 1, Integer::sum);
            }
        }
        List<VehicleRequest> vehicles = vehiclesOf(tickets);
        if (counts.isEmpty() && vehicles.isEmpty()) {
            for (Ticket t : tickets) {
                if (t instanceof PassengerTicket p) {
                    counts.put(p.getSeatCategory(), 1);
                    break;
                }
            }
        }
        List<SeatRequest> seats = new ArrayList<>();
        counts.forEach((category, count) -> seats.add(new SeatRequest(category, count)));
        return new InventoryRequest(seats, vehicles);
    }

    /** Πόσα πρέπει να πληρώσει (θετικό) ή να πάρει πίσω (αρνητικό, με πολιτική επιστροφής) ο πελάτης. */
    private BigDecimal categoryChangeDue(Booking booking, Map<PassengerTicket, PriceQuote.PassengerPrice> prices) {
        BigDecimal raw = amountDue(prices);
        if (raw.signum() >= 0) {
            return raw;
        }
        BigDecimal rate = refundPolicy instanceof StandardRefundPolicy std
                ? std.fareRate(booking.getTrip(), now()) : BigDecimal.ONE;
        return raw.negate().multiply(rate).setScale(2, RoundingMode.HALF_UP).negate();
    }

    /** Πόσα πρέπει να πληρώσει (θετικό) ή να πάρει πίσω (αρνητικό) ο πελάτης με τις νέες τιμές. */
    private static BigDecimal amountDue(Map<PassengerTicket, PriceQuote.PassengerPrice> prices) {
        BigDecimal due = BigDecimal.ZERO;
        for (Map.Entry<PassengerTicket, PriceQuote.PassengerPrice> entry : prices.entrySet()) {
            due = due.add(entry.getValue().finalPrice()).subtract(entry.getKey().getFinalPrice());
        }
        return due;
    }

    public synchronized void synchronizeVoyageBookings(Trip trip) {
        VoyageBookings.update(bookings, trip, (booking, noShows) -> {
            if (booking.getAgency() != null) {
                agencyNoShowHandler.accept(booking, noShows);
            } else {
                refundNoShowPortFees(booking, noShows);
            }
        });
        retryPendingNoShowRefunds(trip);
    }

    public synchronized void refundNoShowPortFees(Booking booking, List<Ticket> noShows) {
        if (booking == null || booking.getAgency() != null || noShows == null || noShows.isEmpty()) {
            return;
        }
        BigDecimal portFees = outstandingNoShowPortFees(booking, noShows);
        if (portFees.signum() <= 0) {
            markNoShowRefundSucceeded(booking.getBookingCode());
            return;
        }
        if (unresolved.containsKey(booking.getBookingCode())) {
            try {
                reconcileBookingPayment(booking.getBookingCode());
            } catch (BookingException stillPending) {
                // η πληρωμή είναι ακόμη αβέβαιη· η επιστροφή ξαναδοκιμάζεται αργότερα
            }
            // Σε κάθε περίπτωση η επιστροφή των λιμενικών μένει καταγεγραμμένη ως εκκρεμής και την
            // εκτελεί το retryPendingNoShowRefunds (δεν χάνεται αν η συμφιλίωση πέτυχε).
            saveNoShowPending(booking.getBookingCode());
            return;
        }
        pendingRefund = new PendingRefund(NOSHOW_REFUND_REASON, "NOSHOW", ticketNumbers(noShows), null, Map.of());
        try {
            refund(booking, portFees, NOSHOW_REFUND_REASON, noShowAttemptId(booking.getBookingCode()));
            save(booking);
            markNoShowRefundSucceeded(booking.getBookingCode());
        } catch (BookingException failure) {
            saveNoShowPending(booking.getBookingCode());
        } finally {
            pendingRefund = null;
        }
    }

    public synchronized void retryPendingNoShowRefunds() {
        retryPendingNoShowRefunds(null);
    }

    private void retryPendingNoShowRefunds(Trip trip) {
        for (PendingServiceCall call : pendingCalls.findAll()) {
            if (!"NOSHOW_PORT_FEE_REFUND".equals(call.getOperationType())
                    || call.getStatus() == ServiceCallStatus.SUCCEEDED
                    || call.getStatus() == ServiceCallStatus.ABANDONED
                    || (trip == null && call.getLastAttemptAt() != null
                            && now().isBefore(call.getLastAttemptAt().plusMinutes(1)))) {
                continue;
            }
            Booking booking = bookings.findById(call.getPayload()).orElse(null);
            if (booking == null || booking.getAgency() != null || (trip != null && !booking.getTrip().equals(trip))) {
                continue;
            }
            List<Ticket> noShows = booking.getTickets().stream()
                    .filter(ticket -> ticket.getStatus() == TicketStatus.NO_SHOW)
                    .toList();
            refundNoShowPortFees(booking, noShows);
        }
    }

    private BigDecimal outstandingNoShowPortFees(Booking booking, List<Ticket> noShows) {
        BigDecimal due = BigDecimal.ZERO;
        for (Ticket ticket : noShows) {
            due = due.add(ticket.getPortFee());
        }
        return due.subtract(refundedNoShowPortFees(booking)).max(BigDecimal.ZERO);
    }

    /** Πόσα λιμενικά NO_SHOW έχουν ήδη επιστραφεί σε αυτή την κράτηση. */
    private static BigDecimal refundedNoShowPortFees(Booking booking) {
        BigDecimal already = BigDecimal.ZERO;
        for (Payment payment : booking.getPayments()) {
            if (payment.getTransactionType() == TransactionType.REFUND
                    && payment.getStatus() == TransactionStatus.SUCCEEDED
                    && NOSHOW_REFUND_REASON.equals(payment.getReason())) {
                already = already.add(payment.getAmount());
            }
        }
        return already;
    }

    private void saveNoShowPending(String bookingCode) {
        String callId = "NOSHOW-REFUND-" + bookingCode;
        PendingServiceCall existing = pendingCalls.findById(callId).orElse(null);
        int retries = existing == null ? 0 : existing.getRetryCount();
        pendingCalls.save(callId, new PendingServiceCall(callId, ExternalService.PAYMENT_GATEWAY,
                "NOSHOW_PORT_FEE_REFUND", bookingCode, retries, now(), ServiceCallStatus.PENDING));
    }

    private void markNoShowRefundSucceeded(String bookingCode) {
        String callId = "NOSHOW-REFUND-" + bookingCode;
        pendingCalls.findById(callId).ifPresent(call -> {
            call.setStatus(ServiceCallStatus.SUCCEEDED);
            call.setLastAttemptAt(now());
            pendingCalls.save(callId, call);
        });
    }

    private static UUID noShowAttemptId(String bookingCode) {
        return UUID.nameUUIDFromBytes(("NOSHOW-REFUND-" + bookingCode).getBytes(StandardCharsets.UTF_8));
    }

    // ---------------- Αβέβαιες συναλλαγές ----------------

    public record ReconciledPayment(String bookingCode, Optional<BookingConfirmation> confirmation, boolean expired) { }

    public List<ReconciledPayment> reconcileOutstandingCharges() {
        List<String> candidates;
        synchronized (this) {
            candidates = unresolved.entrySet().stream()
                    .filter(entry -> entry.getValue().type() == TransactionType.REFUND
                            || (payments.supportsChargeLookup()
                                    && entry.getValue().type() == TransactionType.CHARGE))
                    .map(Map.Entry::getKey).limit(4).toList();
        }
        List<ReconciledPayment> resolved = new ArrayList<>();
        for (String code : candidates) {
            synchronized (this) {
                UnresolvedAttempt attempt = unresolved.get(code);
                if (attempt == null || (attempt.type() != TransactionType.CHARGE
                        && attempt.type() != TransactionType.REFUND)) {
                    continue;
                }
                try {
                    var confirmation = reconcileBookingPayment(code);
                    boolean expired = bookings.findById(code)
                            .map(booking -> booking.getStatus() == BookingStatus.EXPIRED).orElse(false);
                    resolved.add(new ReconciledPayment(code, confirmation, expired));
                } catch (BookingException pending) {
                    UnresolvedAttempt current = unresolved.remove(code);
                    if (current != null) {
                        unresolved.put(code, current);
                    }
                } catch (RuntimeException broken) {
                    // Μια κράτηση με πρόβλημα (π.χ. δεν υπάρχει πια) δεν σταματά τον έλεγχο των υπολοίπων.
                    if (bookings.findById(code).isEmpty()) {
                        unresolved.remove(code);
                    }
                }
            }
        }
        return resolved;
    }

    @Override
    public synchronized void reconcilePayment(String bookingCode) throws BookingException {
        reconcileBookingPayment(bookingCode);
    }

    @Override
    public synchronized Optional<BookingConfirmation> reconcileBookingPayment(String bookingCode)
            throws BookingException {
        UnresolvedAttempt attempt = unresolved.get(bookingCode);
        if (attempt == null) {
            return bookings.findById(bookingCode).filter(booking -> booking.getStatus() == BookingStatus.CONFIRMED)
                    .map(booking -> new BookingConfirmation(bookingCode, booking.getStatus(),
                            ticketNumbers(booking.getTickets()), booking.getTotalAmount(), now()));
        }
        Booking booking = bookings.findById(bookingCode).orElseThrow();
        Tracking info = tracking.get(bookingCode);
        PaymentMethodType method = info == null ? null : info.method;
        if (attempt.type() == TransactionType.CHARGE && method != null && attempt.amount() != null) {
            var request = new PaymentRequest(bookingCode, attempt.amount(), method);
            if (attempt.capturedPayment() != null) {
                reverseCapture(booking, request, attempt);
                return Optional.empty();
            }
            Optional<PaymentReceipt> found = payments.findCharge(request, attempt.id());
            if (found.isPresent()) {
                PaymentReceipt capture = found.get();
                if (capture.status() != TransactionStatus.SUCCEEDED || capture.transactionId().isBlank()
                        || !bookingCode.equals(capture.bookingCode()) || capture.method() != method
                        || capture.amount().compareTo(attempt.amount()) != 0) {
                    throw unresolvedError();
                }
                return settleRecoveredCharge(booking, info, attempt, request, capture);
            }
        }
        if (attempt.type() == TransactionType.REFUND) {
            return recoverUnresolvedRefund(booking, info, attempt, method);
        }
        boolean noEffect = payments.hasNoPaymentEffect(attempt.id(), attempt.type(), method, attempt.amount());
        if (!noEffect) {
            throw unresolvedError();
        }
        finishReconciliation(booking, info, attempt, false);
        return Optional.empty();
    }

    /**
     * Επανάληψη της ίδιας επιστροφής με το αρχικό ID. Αν ο πάροχος την έχει ήδη εκτελέσει,
     * ολοκληρώνεται η τοπική ακύρωση χωρίς δεύτερη κίνηση χρημάτων.
     */
    private Optional<BookingConfirmation> recoverUnresolvedRefund(Booking booking, Tracking info,
            UnresolvedAttempt attempt, PaymentMethodType method) throws BookingException {
        if (attempt.operation() == null) {
            if (!payments.hasNoRefundEffect(booking, attempt.id(), method, attempt.amount())) {
                throw unresolvedError();
            }
            finishReconciliation(booking, info, attempt, false);
            return Optional.empty();
        }
        String reason = attempt.reason();
        RefundRequest request = new RefundRequest(booking.getBookingCode(), attempt.amount(), reason);
        RefundReceipt receipt = null;
        try {
            receipt = payments.refund(request, attempt.id());
        } catch (BookingException failure) {
            if (failure.reason() == Reason.PAYMENT_FAILED) {
                finishReconciliation(booking, info, attempt, false);
                return Optional.empty();
            }
        } catch (RuntimeException ignored) {
            // Η έκβαση μένει άγνωστη· ελέγχεται αν ο πάροχος επιβεβαιώνει ότι δεν κινήθηκαν χρήματα.
        }
        if (receipt != null && booking.getBookingCode().equals(receipt.bookingCode())
                && attempt.amount().compareTo(receipt.amount()) == 0
                && receipt.status() == TransactionStatus.SUCCEEDED
                && receipt.transactionId() != null && !receipt.transactionId().isBlank()) {
            recordRecoveredRefund(booking, receipt, method, reason);
            completeRecoveredRefund(booking, info, attempt);
            finishReconciliation(booking, info, attempt, false);
            if ("NOSHOW".equals(attempt.operation())) {
                markNoShowRefundSucceeded(booking.getBookingCode());
            }
            return Optional.empty();
        }
        boolean noEffect = payments.hasNoRefundEffect(booking, attempt.id(), method, attempt.amount());
        if (!noEffect) {
            throw unresolvedError();
        }
        finishReconciliation(booking, info, attempt, false);
        return Optional.empty();
    }

    private void recordRecoveredRefund(Booking booking, RefundReceipt receipt, PaymentMethodType method,
            String reason) {
        boolean already = booking.getPayments().stream()
                .anyMatch(payment -> payment.getTransactionType() == TransactionType.REFUND
                        && payment.getStatus() == TransactionStatus.SUCCEEDED
                        && receipt.transactionId().equals(payment.getTransactionId()));
        if (already) {
            return;
        }
        boolean chargeHadGateway = booking.getPayments().stream().anyMatch(p ->
                p.getTransactionType() == TransactionType.CHARGE
                && p.getStatus() == TransactionStatus.SUCCEEDED
                && p.getGatewayName() != null);
        Payment payment = new Payment(receipt.transactionId(), TransactionType.REFUND, receipt.amount(),
                receipt.refundedAt());
        payment.setStatus(TransactionStatus.SUCCEEDED);
        String origin = method == null ? null : payments.origin(method);
        if (origin == null) {
            origin = booking.getPayments().stream()
                    .filter(p -> p.getTransactionType() == TransactionType.CHARGE
                            && p.getStatus() == TransactionStatus.SUCCEEDED
                            && p.getGatewayName() != null)
                    .map(Payment::getGatewayName)
                    .findFirst().orElse(null);
        }
        payment.setGatewayName(chargeHadGateway && !receipt.transactionId().startsWith("SIM-") ? origin : null);
        payment.setReason(reason);
        booking.addPayment(payment);
    }

    private void completeRecoveredRefund(Booking booking, Tracking info, UnresolvedAttempt attempt)
            throws BookingException {
        String operation = attempt.operation() == null ? "CANCEL" : attempt.operation();
        switch (operation) {
            case "NOSHOW" -> {
                // Τα εισιτήρια έχουν ήδη γίνει NO_SHOW πριν από την επιστροφή.
            }
            case "TRIP_CANCEL" -> {
                if (booking.getStatus() == BookingStatus.CONFIRMED) {
                    Tracking tracked = tracking.get(booking.getBookingCode());
                    if (tracked != null) {
                        try {
                            inventory.settle(tracked.hold.holdId(), Optional.empty(), () -> { });
                        } catch (BookingException holdGone) {
                            if (holdGone.reason() != Reason.HOLD_NOT_FOUND) {
                                throw holdGone;
                            }
                        }
                    }
                    booking.tripCancelled();
                }
            }
            case "CATEGORY_CHANGE" -> completeRecoveredCategoryChange(booking, info, attempt);
            case "PASSENGER_CATEGORY" -> completeRecoveredPassengerCategory(booking, info, attempt);
            default -> completeRecoveredCancellation(booking, info, attempt);
        }
    }

    private void completeRecoveredCancellation(Booking booking, Tracking info, UnresolvedAttempt attempt)
            throws BookingException {
        if (booking.getStatus() != BookingStatus.CONFIRMED && booking.getStatus() != BookingStatus.COMPLETED) {
            return;
        }
        List<Ticket> toCancel = new ArrayList<>();
        if (attempt.ticketNumbers().isEmpty()) {
            booking.getTickets().stream()
                    .filter(ticket -> ticket.getStatus() != TicketStatus.CANCELLED && !ticket.isCheckedIn())
                    .forEach(toCancel::add);
        } else {
            for (String number : attempt.ticketNumbers()) {
                booking.getTickets().stream()
                        .filter(ticket -> ticket.getTicketNumber().equals(number)
                                && ticket.getStatus() != TicketStatus.CANCELLED && !ticket.isCheckedIn())
                        .findFirst().ifPresent(toCancel::add);
            }
        }
        if (toCancel.isEmpty()) {
            return;
        }
        List<Ticket> remaining = active(booking);
        remaining.removeAll(toCancel);
        Runnable finalizeCancel = () -> {
            booking.completeApprovedCancellation(toCancel);
            applyRecoveredPrices(booking, attempt);
        };
        if (info != null) {
            try {
                inventory.settle(info.hold.holdId(), inventoryOf(remaining), finalizeCancel::run);
            } catch (BookingException holdGone) {
                if (holdGone.reason() != Reason.HOLD_NOT_FOUND) {
                    throw holdGone;
                }
                finalizeCancel.run();
            }
        } else {
            finalizeCancel.run();
        }
    }

    private void completeRecoveredCategoryChange(Booking booking, Tracking info, UnresolvedAttempt attempt)
            throws BookingException {
        if (info == null || attempt.ticketNumbers().isEmpty() || attempt.detail() == null) {
            return;
        }
        PassengerTicket ticket = passengerTicket(booking, attempt.ticketNumbers().get(0));
        SeatCategory newCategory = SeatCategory.valueOf(attempt.detail());
        if (newCategory == ticket.getSeatCategory()) {
            return;
        }

        List<Ticket> activeTickets = active(booking);
        Function<PassengerTicket, SeatCategory> categories =
                passenger -> passenger == ticket ? newCategory : passenger.getSeatCategory();
        var cabinTags = cabinAssignments(activeTickets, categories);
        InventoryRequest after = inventoryOf(activeTickets, categories, cabinTags::get).orElseThrow();
        inventory.settle(info.hold.holdId(), Optional.of(after), () -> { });
        ticket.setSeatCategory(newCategory);
        if (newCategory != SeatCategory.NUMBERED_SEAT && ticket.getSeatNumber() != null
                && !ticket.getSeatNumber().startsWith("CABIN_")) {
            ticket.setSeatNumber(null);
        }
        activeTickets.stream().filter(PassengerTicket.class::isInstance).map(PassengerTicket.class::cast)
                .filter(p -> p == ticket || cabinTags.containsKey(p)
                        || (p.getSeatNumber() != null && p.getSeatNumber().startsWith("CABIN_")))
                .forEach(p -> p.setSeatNumber(cabinTags.get(p)));
        applyRecoveredPrices(booking, attempt);
        assignNumberedSeats(booking);
        booking.recalculateTotal();
    }

    private void completeRecoveredPassengerCategory(Booking booking, Tracking info, UnresolvedAttempt attempt)
            throws BookingException {
        if (info == null || attempt.ticketNumbers().isEmpty() || attempt.detail() == null) {
            return;
        }
        PassengerTicket ticket = passengerTicket(booking, attempt.ticketNumbers().get(0));
        String[] parts = attempt.detail().split("\\|", 2);
        PassengerCategory newCategory = PassengerCategory.valueOf(parts[0]);
        String cleanedDoc = parts.length < 2 || parts[1].isBlank() ? null : parts[1];

        List<Ticket> activeTickets = active(booking);
        var cabinTags = cabinAssignmentsForPassengerChange(activeTickets, ticket, newCategory);
        InventoryRequest after = inventoryOfForPassengerChange(activeTickets, ticket, newCategory, cabinTags::get);
        inventory.settle(info.hold.holdId(), Optional.of(after), () -> { });
        ticket.setPassengerCategory(newCategory);
        ticket.setDiscountDocumentNumber(cleanedDoc);
        if (newCategory == PassengerCategory.INFANT) {
            ticket.setSeatNumber(null);
        } else {
            cabinTags.forEach(PassengerTicket::setSeatNumber);
        }
        applyRecoveredPrices(booking, attempt);
        assignNumberedSeats(booking);
        booking.recalculateTotal();
    }

    private Optional<BookingConfirmation> settleRecoveredCharge(Booking booking, Tracking info,
            UnresolvedAttempt attempt, PaymentRequest request, PaymentReceipt capture) throws BookingException {
        if (booking.getStatus() == BookingStatus.CONFIRMED && booking.getPayments().stream()
                .anyMatch(payment -> payment.getTransactionType() == TransactionType.CHARGE
                        && payment.getTransactionId().equals(capture.transactionId()))) {
            finishReconciliation(booking, info, attempt, false);
            return Optional.of(new BookingConfirmation(booking.getBookingCode(), booking.getStatus(),
                    ticketNumbers(booking.getTickets()), booking.getTotalAmount(), capture.paidAt()));
        }
        if (booking.getStatus() == BookingStatus.PENDING
                && capture.amount().compareTo(booking.getTotalAmount()) == 0
                && isValidPaymentTimestamp(booking, info, capture.paidAt())
                && !now().isAfter(info.priceValidUntil) && !now().isAfter(info.hold.expiresAt())) {
            boolean issued = false;
            try {
                inventory.settle(info.hold.holdId(), Optional.of(inventoryOf(booking)), () -> {
                    if (!booking.confirmPayment(capturedPayment(capture))) {
                        throw expired();
                    }
                });
                issued = true;
            } catch (BookingException unavailable) {
                if (unavailable.reason() != Reason.HOLD_EXPIRED && unavailable.reason() != Reason.HOLD_NOT_FOUND
                        && unavailable.reason() != Reason.SALES_CLOSED
                        && unavailable.reason() != Reason.NO_AVAILABILITY) {
                    throw unavailable;
                }
            }
            if (issued) {
                finishReconciliation(booking, info, attempt, false);
                return Optional.of(new BookingConfirmation(booking.getBookingCode(), booking.getStatus(),
                        ticketNumbers(booking.getTickets()), booking.getTotalAmount(), capture.paidAt()));
            }
        }

        // Οι αλλαγές εκδομένων κρατήσεων εφαρμόζονται μόνο από τη δική τους επιβεβαιωμένη ροή.
        var reversal = new UnresolvedAttempt(attempt.id(), attempt.type(), attempt.amount(), capture, UUID.randomUUID());
        unresolved.put(booking.getBookingCode(), reversal);
        reverseCapture(booking, request, reversal);
        return Optional.empty();
    }

    private void reverseCapture(Booking booking, PaymentRequest request, UnresolvedAttempt attempt)
            throws BookingException {
        reverseAndRecord(booking, request, attempt);
        finishReconciliation(booking, tracking.get(booking.getBookingCode()), attempt, true);
    }

    private void reverseAndRecord(Booking booking, PaymentRequest request, UnresolvedAttempt attempt)
            throws BookingException {
        PaymentReceipt capture = attempt.capturedPayment();
        // Αποθηκεύεται και πριν από κάθε επανάληψη, με το ίδιο αναγνωριστικό επιστροφής.
        save(booking);
        RefundReceipt result = payments.reverseRecoveredCharge(request, capture, attempt.reversalId());
        if (result == null || result.status() != TransactionStatus.SUCCEEDED || result.transactionId().isBlank()
                || !booking.getBookingCode().equals(result.bookingCode())
                || result.amount().compareTo(capture.amount()) != 0) {
            throw unresolvedError();
        }
        booking.addPayment(capturedPayment(capture));
        var refund = new Payment(result.transactionId(), TransactionType.REFUND, result.amount(), result.refundedAt());
        refund.setStatus(TransactionStatus.SUCCEEDED);
        refund.setGatewayName(payments.origin(request.method()));
        refund.setReason("Αντιλογισμός πληρωμής χωρίς έκδοση");
        booking.getPayments().stream().filter(payment -> payment.getTransactionType() == TransactionType.CHARGE
                && payment.getTransactionId().equals(capture.transactionId())).findFirst().ifPresent(refund::setReverses);
        booking.addPayment(refund);
    }

    private Payment capturedPayment(PaymentReceipt capture) {
        var payment = new Payment(capture.transactionId(), TransactionType.CHARGE, capture.amount(), capture.paidAt());
        payment.setStatus(TransactionStatus.SUCCEEDED);
        payment.setGatewayName(payments.origin(capture.method()));
        return payment;
    }

    private void finishReconciliation(Booking booking, Tracking info, UnresolvedAttempt attempt, boolean reversed)
            throws BookingException {
        String code = booking.getBookingCode();
        unresolved.remove(code);
        booking.setPaymentUnresolved(false);
        try {
            if (reversed && booking.getStatus() == BookingStatus.PENDING) {
                booking.expireAfterPaymentReversal();
            }
            if (booking.expireIfOverdue() || (reversed && booking.getStatus() == BookingStatus.EXPIRED)) {
                releaseSeats(booking);
            } else {
                save(booking);
            }
        } catch (BookingException | RuntimeException failure) {
            unresolved.put(code, attempt);
            booking.setPaymentUnresolved(true);
            throw failure;
        }
        if (info != null && inventory instanceof TripInventoryService service) {
            service.setPaymentUnresolved(info.hold.holdId(), false);
        }
        String callId = "RECONCILE-" + code;
        pendingCalls.findById(callId).ifPresent(call -> {
            call.setStatus(ServiceCallStatus.SUCCEEDED);
            call.setLastAttemptAt(now());
            pendingCalls.save(callId, call);
        });
    }

    // ---------------- Πληρωμές ----------------

    /**
     * Χρεώνει και επιστρέφει την επιτυχημένη {@link Payment}. Η απορριφθείσα πληρωμή καταγράφεται
     * στην κράτηση και πετά PAYMENT_FAILED. Άγνωστη έκβαση κλειδώνει την κράτηση (PAYMENT_UNRESOLVED).
     */
    private Payment charge(Booking booking, PaymentRequest request, Tracking initialHold) throws BookingException {
        UUID attempt = UUID.randomUUID();
        beforePayment(booking, attempt, TransactionType.CHARGE, request.amount());
        PaymentReceipt receipt;
        try {
            receipt = payments.charge(request, attempt);
        } catch (BookingException failure) {
            if (failure.reason() == Reason.PAYMENT_FAILED) {
                recordFailed(booking, "FAILED-" + attempt, request.amount());
                throw failure;
            }
            throw markUnresolved(booking, attempt, TransactionType.CHARGE, request.amount(), failure);
        } catch (RuntimeException failure) {
            throw markUnresolved(booking, attempt, TransactionType.CHARGE, request.amount(), failure);
        }
        if (receipt == null || !request.bookingCode().equals(receipt.bookingCode())
                || request.amount().compareTo(receipt.amount()) != 0 || request.method() != receipt.method()) {
            throw markUnresolved(booking, attempt, TransactionType.CHARGE, request.amount(), null);       // απόδειξη για άλλη συναλλαγή
        }
        if (receipt.status() == TransactionStatus.FAILED) {
            String transactionId = receipt.transactionId().isBlank() ? "FAILED-" + attempt : receipt.transactionId();
            recordFailed(booking, transactionId, request.amount());
            throw new BookingException("Η πληρωμή απορρίφθηκε.", Reason.PAYMENT_FAILED);
        }
        if (receipt.status() != TransactionStatus.SUCCEEDED
                || receipt.transactionId().isBlank()
                || !isValidPaymentTimestamp(booking, initialHold, receipt.paidAt())) {
            throw markUnresolved(booking, attempt, TransactionType.CHARGE, request.amount(), null);
        }
        Payment payment = new Payment(receipt.transactionId(), TransactionType.CHARGE, receipt.amount(),
                receipt.paidAt());
        payment.setStatus(TransactionStatus.SUCCEEDED);
        payment.setGatewayName(payments.origin(request.method()));
        payment.setBankReference(attempt.toString());
        return payment;
    }

    private static boolean isValidPaymentTimestamp(Booking booking, Tracking initialHold, LocalDateTime paidAt) {
        if (initialHold != null) {
            return !paidAt.isBefore(initialHold.hold.createdAt())
                    && !paidAt.isAfter(initialHold.hold.expiresAt())
                    && !paidAt.isAfter(initialHold.priceValidUntil)
                    && !paidAt.isAfter(booking.getExpiresAt());
        }
        return !paidAt.isBefore(booking.getCreatedAt());
    }

    /** Επιστρέφει χρήματα και καταγράφει την επιστροφή στην κράτηση. */
    private void refund(Booking booking, BigDecimal amount, String reason) throws BookingException {
        refund(booking, amount, reason, UUID.randomUUID());
    }

    private void refund(Booking booking, BigDecimal amount, String reason, UUID attempt) throws BookingException {
        Tracking info = tracking.get(booking.getBookingCode());
        String origin = info == null || info.method == null ? null : payments.origin(info.method);
        if (origin == null) {
            origin = booking.getPayments().stream()
                    .filter(p -> p.getTransactionType() == TransactionType.CHARGE
                            && p.getStatus() == TransactionStatus.SUCCEEDED
                            && p.getGatewayName() != null)
                    .map(Payment::getGatewayName)
                    .findFirst().orElse(null);
            if (origin != null && payments instanceof gr.tuc.tuclines.service.stub.StubPaymentService) {
                throw new BookingException("Η επιστροφή χρειάζεται σύνδεση με τον αρχικό πάροχο.", Reason.PAYMENT_FAILED);
            }
        }
        beforePayment(booking, attempt, TransactionType.REFUND, amount);
        RefundReceipt receipt;
        try {
            receipt = payments.refund(new RefundRequest(booking.getBookingCode(), amount, reason), attempt);
        } catch (BookingException failure) {
            if (failure.reason() == Reason.PAYMENT_FAILED) {
                save(booking);
                throw failure;          // οριστική άρνηση: τίποτα δεν άλλαξε, ο πελάτης ξαναδοκιμάζει
            }
            throw markUnresolved(booking, pendingAttempt(attempt, TransactionType.REFUND, amount), failure);
        } catch (RuntimeException failure) {
            throw markUnresolved(booking, pendingAttempt(attempt, TransactionType.REFUND, amount), failure);
        }
        if (receipt == null || !booking.getBookingCode().equals(receipt.bookingCode())
                || amount.compareTo(receipt.amount()) != 0) {
            throw markUnresolved(booking, pendingAttempt(attempt, TransactionType.REFUND, amount), null);
        }
        if (receipt.status() == TransactionStatus.FAILED) {
            save(booking);
            throw new BookingException("Η επιστροφή απορρίφθηκε.", Reason.PAYMENT_FAILED);
        }
        if (receipt.status() != TransactionStatus.SUCCEEDED || receipt.transactionId().isBlank()) {
            throw markUnresolved(booking, pendingAttempt(attempt, TransactionType.REFUND, amount), null);
        }
        boolean chargeHadGateway = booking.getPayments().stream().anyMatch(p ->
                p.getTransactionType() == TransactionType.CHARGE
                && p.getStatus() == TransactionStatus.SUCCEEDED
                && p.getGatewayName() != null);
        Payment payment = new Payment(receipt.transactionId(), TransactionType.REFUND, receipt.amount(),
                receipt.refundedAt());
        payment.setStatus(TransactionStatus.SUCCEEDED);
        payment.setGatewayName(chargeHadGateway && !receipt.transactionId().startsWith("SIM-") ? origin : null);
        payment.setReason(reason);
        booking.addPayment(payment);
    }

    private void recordFailed(Booking booking, String transactionId, BigDecimal amount) {
        Payment failed = new Payment(transactionId, TransactionType.CHARGE, amount, now());
        failed.setStatus(TransactionStatus.FAILED);
        if (booking.getStatus() == BookingStatus.PENDING) {
            booking.paymentFailed(failed);      // μένει PENDING (Booking.puml)
        } else {
            booking.addPayment(failed);
        }
        save(booking);
    }

    private BookingException markUnresolved(Booking booking, UUID attempt, TransactionType type,
            BigDecimal amount, Throwable cause) {
        return markUnresolved(booking, new UnresolvedAttempt(attempt, type, amount), cause);
    }

    private BookingException markUnresolved(Booking booking, UnresolvedAttempt pending, Throwable cause) {
        unresolved.put(booking.getBookingCode(), pending);
        booking.setPaymentUnresolved(true);
        Tracking info = tracking.get(booking.getBookingCode());
        if (booking.getStatus() == BookingStatus.PENDING && info != null
                && inventory instanceof TripInventoryService service) {
            service.setPaymentUnresolved(info.hold.holdId(), true);
        }
        save(booking);
        String callId = "RECONCILE-" + booking.getBookingCode();
        PendingServiceCall existing = pendingCalls.findById(callId).orElse(null);
        int retries = existing == null ? 0 : existing.getRetryCount() + 1;
        pendingCalls.save(callId, new PendingServiceCall(callId, ExternalService.PAYMENT_GATEWAY,
                "RECONCILE_PAYMENT", booking.getBookingCode(), retries, now(), ServiceCallStatus.PENDING));
        return new BookingException("Η συναλλαγή πρέπει να ελεγχθεί πριν από νέα ενέργεια.",
                Reason.PAYMENT_UNRESOLVED, cause);
    }

    private static BookingException unresolvedError() {
        return new BookingException("Η συναλλαγή πρέπει να ελεγχθεί πριν από νέα ενέργεια.",
                Reason.PAYMENT_UNRESOLVED);
    }

    // ---------------- Βοηθητικές ----------------

    /** Αν η PENDING κράτηση έληξε, γίνεται EXPIRED και οι θέσεις της ελευθερώνονται. */
    private boolean expireIfOverdue(Booking booking) throws BookingException {
        if (!booking.expireIfOverdue()) {
            return false;
        }
        releaseSeats(booking);
        return true;
    }

    /** Ελευθερώνει τις θέσεις μιας κράτησης που δεν πληρώθηκε. */
    private void releaseSeats(Booking booking) throws BookingException {
        Tracking info = tracking.get(booking.getBookingCode());
        if (info != null) {
            try {
                inventory.release(info.hold.holdId());
            } catch (BookingException alreadyGone) {
                if (alreadyGone.reason() != Reason.HOLD_NOT_FOUND) {    // το απόθεμα την είχε ήδη λήξει
                    throw alreadyGone;
                }
            }
        }
        save(booking);
    }

    private Booking build(String code, Trip trip, Customer customer, BookingRequest request)
            throws BookingException {
        CustomerBookingBuilder builder = new CustomerBookingBuilder();
        builder.forCustomer(customer).withBookingCode(code).forTrip(trip);
        builder.withSystemConfig(config);
        LocalDateTime salesClose = trip.getDepartureDateTime().minusMinutes(
                request.vehicles().isEmpty() ? config.getPassengerSalesCloseMinutes() : config.getVehicleSalesCloseMinutes());
        builder.withMaxExpiresAt(salesClose);
        if (pricing instanceof TariffPricingService tariffs) {
            builder.withPromoCode(tariffs.findPromo(request.promoCode()));
        }
        for (int i = 0; i < request.passengers().size(); i++) {
            PassengerRequest p = request.passengers().get(i);
            builder.addPassenger(new PassengerData(p.fullName(), idDocument(p, i), p.category(), p.seatCategory(),
                    p.discountDocumentNumber(), p.specialNeeds()));
        }
        for (VehicleRequest v : request.vehicles()) {
            int driverIndex = v.driverPassengerIndex();
            if (driverIndex < 0 || driverIndex >= request.passengers().size()) {
                throw invalid("Ο οδηγός πρέπει να είναι επιβάτης της ίδιας κράτησης.");
            }
            builder.addVehicle(new VehicleData(v.licensePlate(), v.category(),
                    idDocument(request.passengers().get(driverIndex), driverIndex)));
        }
        try {
            Booking built = builder.build();
            int paxIdx = 0;
            for (Ticket t : built.getTickets()) {
                if (t instanceof PassengerTicket pt && paxIdx < request.passengers().size()) {
                    pt.setDateOfBirth(request.passengers().get(paxIdx++).dateOfBirth());
                }
            }
            assignCabinTags(built);
            assignNumberedSeats(built);
            return built;
        } catch (IllegalStateException | IllegalArgumentException wrong) {
            throw new BookingException("Μη έγκυρη κράτηση: " + wrong.getMessage(), Reason.INVALID_REQUEST, wrong);
        }
    }

    private static void assignCabinTags(Booking booking) {
        cabinAssignments(booking.getTickets(), PassengerTicket::getSeatCategory)
                .forEach(PassengerTicket::setSeatNumber);
    }

    private void assignNumberedSeats(Booking booking) {
        List<PassengerTicket> targets = new ArrayList<>();
        for (Ticket ticket : booking.getTickets()) {
            if (ticket instanceof PassengerTicket p
                    && p.getStatus() == TicketStatus.ACTIVE
                    && p.getSeatCategory() == SeatCategory.NUMBERED_SEAT
                    && p.getPassengerCategory() != PassengerCategory.INFANT
                    && (p.getSeatNumber() == null || p.getSeatNumber().isBlank()
                            || p.getSeatNumber().startsWith("CABIN_"))) {
                targets.add(p);
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        int capacity = booking.getTrip().getShip().getSeatCapacities().stream()
                .filter(c -> c.getSeatCategory() == SeatCategory.NUMBERED_SEAT)
                .mapToInt(ShipSeatCapacity::getTotalSeats)
                .sum();
        if (capacity <= 0) {
            return;
        }
        java.util.Set<String> occupied = new java.util.HashSet<>();
        LocalDateTime now = SystemClock.getInstance().now();
        for (Booking existing : bookings.findAll()) {
            if (!existing.getTrip().equals(booking.getTrip())) {
                continue;
            }
            if (existing.getStatus() != BookingStatus.PENDING && existing.getStatus() != BookingStatus.CONFIRMED) {
                continue;
            }
            if (existing.getStatus() == BookingStatus.PENDING
                    && existing.getExpiresAt() != null && now.isAfter(existing.getExpiresAt())) {
                continue;
            }
            for (Ticket t : existing.getTickets()) {
                if (t instanceof PassengerTicket p && p.getStatus() == TicketStatus.ACTIVE
                        && p.getSeatCategory() == SeatCategory.NUMBERED_SEAT
                        && p.getSeatNumber() != null && !p.getSeatNumber().isBlank()) {
                    occupied.add(p.getSeatNumber());
                }
            }
        }
        List<String> allSeats = new ArrayList<>(capacity);
        char[] cols = {'A', 'B', 'C', 'D'};
        for (int idx = 0; idx < capacity; idx++) {
            allSeats.add((idx / cols.length + 1) + "" + cols[idx % cols.length]);
        }
        int needed = targets.size();
        // Προτίμηση διαδοχικών θέσεων στην ίδια σειρά (FR-18) πριν τη γραμμική συνέχεια μεταξύ σειρών.
        if (assignConsecutiveRun(allSeats, occupied, targets, needed, cols.length, true)
                || assignConsecutiveRun(allSeats, occupied, targets, needed, cols.length, false)) {
            return;
        }
        int assigned = 0;
        for (String label : allSeats) {
            if (!occupied.contains(label)) {
                targets.get(assigned++).setSeatNumber(label);
                occupied.add(label);
                if (assigned == needed) {
                    return;
                }
            }
        }
    }

    private static boolean assignConsecutiveRun(List<String> allSeats, java.util.Set<String> occupied,
            List<PassengerTicket> targets, int needed, int colsPerRow, boolean sameRowOnly) {
        int runStart = -1;
        int runLen = 0;
        for (int i = 0; i < allSeats.size(); i++) {
            if (!occupied.contains(allSeats.get(i))) {
                if (runStart < 0 || (sameRowOnly && i / colsPerRow != (i - 1) / colsPerRow)) {
                    runStart = i;
                    runLen = 1;
                } else {
                    runLen++;
                }
                if (runLen == needed) {
                    for (int k = 0; k < needed; k++) {
                        String label = allSeats.get(runStart + k);
                        targets.get(k).setSeatNumber(label);
                        occupied.add(label);
                    }
                    return true;
                }
            } else {
                runStart = -1;
                runLen = 0;
            }
        }
        return false;
    }

    private static Map<PassengerTicket, String> cabinAssignments(List<Ticket> tickets,
            Function<PassengerTicket, SeatCategory> categoryOf) {
        Map<SeatCategory, List<PassengerTicket>> byCategory = new java.util.EnumMap<>(SeatCategory.class);
        for (Ticket ticket : tickets) {
            if (ticket instanceof PassengerTicket passenger
                    && passenger.getPassengerCategory() != PassengerCategory.INFANT) {
                SeatCategory category = categoryOf.apply(passenger);
                if (TariffPricingService.cabinBerths(category) > 1) {
                    byCategory.computeIfAbsent(category, ignored -> new ArrayList<>()).add(passenger);
                }
            }
        }
        Map<PassengerTicket, String> tags = new LinkedHashMap<>();
        for (Map.Entry<SeatCategory, List<PassengerTicket>> entry : byCategory.entrySet()) {
            int berths = TariffPricingService.cabinBerths(entry.getKey());
            List<PassengerTicket> occupants = entry.getValue();
            int group = 1;
            for (int i = 0; i < occupants.size(); i += berths) {
                String tag = entry.getKey().name() + "#" + group++;
                for (int j = i; j < Math.min(i + berths, occupants.size()); j++) {
                    tags.put(occupants.get(j), tag);
                }
            }
        }
        return tags;
    }

    private static String idDocument(PassengerRequest passenger, int index) {
        return passenger.idDocument() == null || passenger.idDocument().isBlank()
                ? "P" + index : passenger.idDocument().strip();
    }

    private static Map<PassengerTicket, PriceQuote.PassengerPrice> lockGroupRepricing(
            Map<PassengerTicket, PriceQuote.PassengerPrice> repriced) {
        Map<PassengerTicket, PriceQuote.PassengerPrice> locked = new LinkedHashMap<>();
        for (Map.Entry<PassengerTicket, PriceQuote.PassengerPrice> entry : repriced.entrySet()) {
            PassengerTicket ticket = entry.getKey();
            PriceQuote.PassengerPrice quoted = entry.getValue();
            BigDecimal lockedFare = ticket.getFare();
            BigDecimal lockedPort = ticket.getPortFee();
            BigDecimal lockedService = ticket.getServiceFee();
            BigDecimal discount = quoted.fare().compareTo(lockedFare) == 0
                    ? quoted.discount()
                    : (quoted.fare().signum() == 0 ? BigDecimal.ZERO
                            : quoted.discount().multiply(lockedFare)
                                    .divide(quoted.fare(), 2, java.math.RoundingMode.HALF_UP)
                                    .min(lockedFare));
            BigDecimal finalPrice = lockedFare.subtract(discount).add(lockedPort).add(lockedService);
            locked.put(ticket, new PriceQuote.PassengerPrice(quoted.fullName(), quoted.seatCategory(),
                    lockedFare, discount, lockedPort, lockedService, finalPrice));
        }
        return locked;
    }

    /**
     * Νέες τιμές των ενεργών επιβατών, με το {@code changed} στη ζητούμενη κατηγορία.
     * Τιμολογούνται όλοι μαζί, ώστε ένα σταθερό κουπόνι να μοιραστεί σωστά (BR-19)
     * και να μη δοθεί ολόκληρο σε έναν επιβάτη (ούτε να ξαναδοθεί το μερίδιο όσων ακυρώθηκαν).
     */
    private Map<PassengerTicket, PriceQuote.PassengerPrice> newPrices(Booking booking, PassengerTicket changed,
            SeatCategory category) throws BookingException {
        if (category == null) {
            throw invalid("Λείπει η νέα κατηγορία θέσης.");
        }
        return newPrices(booking, changed, category, List.of());
    }

    private Map<PassengerTicket, PriceQuote.PassengerPrice> newPrices(Booking booking, PassengerTicket changed,
            SeatCategory category, List<Ticket> excluded) throws BookingException {
        return newPrices(booking, changed, category, excluded, null, null, null);
    }

    /**
     * Κοινή τιμολόγηση των αλλαγών: ο {@code changed} παίρνει νέα θέση {@code category} ή/και ο
     * {@code categoryTarget} νέα κατηγορία επιβάτη {@code newCategory} (με δικαιολογητικό {@code discountDoc}).
     */
    private Map<PassengerTicket, PriceQuote.PassengerPrice> newPrices(Booking booking, PassengerTicket changed,
            SeatCategory category, List<Ticket> excluded, PassengerTicket categoryTarget,
            PassengerCategory newCategory, String discountDoc) throws BookingException {
        BookingRequest original = tracking.get(booking.getBookingCode()).request;
        LocalDate depDate = booking.getTrip().getOriginalDepartureDateTime().toLocalDate();
        List<PassengerTicket> tickets = new ArrayList<>();
        List<Integer> survivingIndices = new ArrayList<>();
        List<PassengerRequest> currentPassengers = new ArrayList<>();
        List<PassengerRequest> passengers = new ArrayList<>();
        boolean hasCancelledPassenger = false;
        int index = 0;                      // θέση του επιβάτη στο αρχικό αίτημα
        for (Ticket t : booking.getTickets()) {
            if (t instanceof PassengerTicket p) {
                int origIdx = index;
                PassengerRequest before = original.passengers().get(index++);
                if (p.getStatus() == TicketStatus.ACTIVE && !excluded.contains(p)) {
                    SeatCategory seat = p == changed ? category : p.getSeatCategory();
                    tickets.add(p);
                    survivingIndices.add(origIdx);
                    LocalDate dob = p.getPassengerCategory() == before.category()
                            ? before.dateOfBirth()
                            : syntheticBirthDate(p.getPassengerCategory(),
                                    booking.getTrip().getOriginalDepartureDateTime().toLocalDate());
                    currentPassengers.add(new PassengerRequest(p.getFullName(), dob, p.getPassengerCategory(),
                            p.getSeatCategory(), p.getDiscountDocumentNumber(), before.specialNeeds()));
                    if (p == categoryTarget) {
                        // Νέα κατηγορία: η πραγματική ημερομηνία γέννησης, ώστε να ελεγχθεί η ηλικία.
                        LocalDate realDob = p.getDateOfBirth() != null ? p.getDateOfBirth() : before.dateOfBirth();
                        LocalDate newDob = realDob != null ? realDob : syntheticBirthDate(newCategory, depDate);
                        passengers.add(new PassengerRequest(p.getFullName(), newDob, newCategory, seat, discountDoc,
                                before.specialNeeds()));
                    } else {
                        passengers.add(new PassengerRequest(p.getFullName(), dob, p.getPassengerCategory(),
                                seat, p.getDiscountDocumentNumber(), before.specialNeeds()));
                    }
                } else if (p.getStatus() == TicketStatus.CANCELLED || excluded.contains(p)) {
                    hasCancelledPassenger = true;
                }
            }
        }
        if (hasCancelledPassenger && original.promoCode() != null && !original.promoCode().isBlank()) {
            if (pricing instanceof TariffPricingService tps) {
                DiscountRule rule = tps.findPromo(original.promoCode());
                if (rule != null && rule.getDiscountType() == DiscountType.PROMO_FIXED_AMOUNT) {
                    PriceQuote origNoPromo = pricing.quote(new PricingRequest(original.tripCode(), original.routeCode(),
                            original.departureDate(), original.passengers(), List.of(), null));
                    PriceQuote origWithPromo = pricing.quote(new PricingRequest(original.tripCode(), original.routeCode(),
                            original.departureDate(), original.passengers(), List.of(), original.promoCode()));
                    BigDecimal remainingCoupon = BigDecimal.ZERO;
                    for (int origIdx : survivingIndices) {
                        BigDecimal share = origWithPromo.passengers().get(origIdx).discount()
                                .subtract(origNoPromo.passengers().get(origIdx).discount())
                                .max(BigDecimal.ZERO);
                        remainingCoupon = remainingCoupon.add(share);
                    }
                    PriceQuote newNoPromo = pricing.quote(new PricingRequest(original.tripCode(), original.routeCode(),
                            original.departureDate(), passengers, List.of(), null));
                    validateQuote(passengers, List.of(), newNoPromo);
                    return distributeRemainingCoupon(tickets, newNoPromo.passengers(), remainingCoupon);
                }
            }
            PriceQuote currentWithPromo = pricing.quote(new PricingRequest(original.tripCode(), original.routeCode(),
                    original.departureDate(), currentPassengers, List.of(), original.promoCode()));
            validateQuote(currentPassengers, List.of(), currentWithPromo);
            BigDecimal currentDiscountSum = BigDecimal.ZERO;
            for (PassengerTicket activeTicket : tickets) {
                currentDiscountSum = currentDiscountSum.add(activeTicket.getDiscountAmount());
            }
            if (currentWithPromo.discountTotal().compareTo(currentDiscountSum) > 0) {
                PriceQuote currentNoPromo = pricing.quote(new PricingRequest(original.tripCode(), original.routeCode(),
                        original.departureDate(), currentPassengers, List.of(), null));
                validateQuote(currentPassengers, List.of(), currentNoPromo);
                BigDecimal remainingCoupon = currentDiscountSum.subtract(currentNoPromo.discountTotal())
                        .max(BigDecimal.ZERO);

                PriceQuote newNoPromo = pricing.quote(new PricingRequest(original.tripCode(), original.routeCode(),
                        original.departureDate(), passengers, List.of(), null));
                validateQuote(passengers, List.of(), newNoPromo);
                return distributeRemainingCoupon(tickets, newNoPromo.passengers(), remainingCoupon);
            }
        }
        PriceQuote quote = pricing.quote(new PricingRequest(original.tripCode(), original.routeCode(),
                original.departureDate(), passengers, List.of(), original.promoCode()));
        validateQuote(passengers, List.of(), quote);
        Map<PassengerTicket, PriceQuote.PassengerPrice> prices = new LinkedHashMap<>();
        for (int i = 0; i < tickets.size(); i++) {
            prices.put(tickets.get(i), quote.passengers().get(i));
        }
        return prices;
    }

    private static Map<PassengerTicket, PriceQuote.PassengerPrice> distributeRemainingCoupon(
            List<PassengerTicket> tickets, List<PriceQuote.PassengerPrice> baseLines, BigDecimal remainingCoupon) {
        int count = tickets.size();
        BigDecimal[] net = new BigDecimal[count];
        BigDecimal netTotal = BigDecimal.ZERO;
        for (int i = 0; i < count; i++) {
            PriceQuote.PassengerPrice line = baseLines.get(i);
            net[i] = line.fare().subtract(line.discount()).max(BigDecimal.ZERO);
            netTotal = netTotal.add(net[i]);
        }

        BigDecimal[] extraDiscount = new BigDecimal[count];
        for (int i = 0; i < count; i++) {
            extraDiscount[i] = BigDecimal.ZERO;
        }
        if (netTotal.signum() > 0 && remainingCoupon.signum() > 0) {
            BigDecimal coupon = remainingCoupon.setScale(2, RoundingMode.HALF_UP).min(netTotal);
            BigDecimal[] remainingNet = new BigDecimal[count];
            BigDecimal left = coupon;
            for (int i = 0; i < count; i++) {
                BigDecimal base = coupon.multiply(net[i]).divide(netTotal, 2, RoundingMode.DOWN);
                BigDecimal applied = base.min(net[i]);
                extraDiscount[i] = applied;
                remainingNet[i] = net[i].subtract(applied);
                left = left.subtract(applied);
            }
            while (left.signum() > 0) {
                boolean progressed = false;
                for (int i = count - 1; i >= 0 && left.signum() > 0; i--) {
                    if (remainingNet[i].signum() > 0) {
                        BigDecimal step = left.min(remainingNet[i]);
                        extraDiscount[i] = extraDiscount[i].add(step);
                        remainingNet[i] = remainingNet[i].subtract(step);
                        left = left.subtract(step);
                        progressed = true;
                    }
                }
                if (!progressed) {
                    break;
                }
            }
        }

        Map<PassengerTicket, PriceQuote.PassengerPrice> prices = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            PriceQuote.PassengerPrice line = baseLines.get(i);
            BigDecimal totalDiscount = line.discount().add(extraDiscount[i]);
            BigDecimal finalPrice = line.fare().subtract(totalDiscount).add(line.portFee()).add(line.serviceFee());
            prices.put(tickets.get(i), new PriceQuote.PassengerPrice(line.fullName(), line.seatCategory(),
                    line.fare(), totalDiscount, line.portFee(), line.serviceFee(), finalPrice));
        }
        return prices;
    }

    private static void applyQuotePrices(Booking booking, PriceQuote quote) {
        List<Ticket> tickets = booking.getTickets();
        int passengers = quote.passengers().size();
        for (int i = 0; i < passengers; i++) {
            PriceQuote.PassengerPrice line = quote.passengers().get(i);
            tickets.get(i).setPrice(line.fare(), line.discount(), line.portFee(), line.serviceFee());
        }
        for (int i = 0; i < quote.vehicles().size(); i++) {
            BigDecimal fare = quote.vehicles().get(i).fare();
            tickets.get(passengers + i).setPrice(fare, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }
        booking.recalculateTotal();
    }

    private void releaseOnRollback(Hold hold, Throwable primary) {
        try {
            inventory.release(hold.holdId());
        } catch (BookingException | RuntimeException releaseFailure) {
            primary.addSuppressed(releaseFailure);
        }
    }

    private static void validateQuote(List<PassengerRequest> passengers, List<VehicleRequest> vehicles,
            PriceQuote quote) throws BookingException {
        if (quote == null
                || quote.passengers().size() != passengers.size()
                || quote.vehicles().size() != vehicles.size()) {
            throw invalid("Η προσφορά τιμής δεν αντιστοιχεί στο αίτημα κράτησης.");
        }
        BigDecimal expectedTotal = BigDecimal.ZERO;
        for (int i = 0; i < passengers.size(); i++) {
            PassengerRequest req = passengers.get(i);
            PriceQuote.PassengerPrice line = quote.passengers().get(i);
            if (!req.fullName().equals(line.fullName()) || req.seatCategory() != line.seatCategory()
                    || line.fare().signum() < 0 || line.discount().signum() < 0
                    || line.portFee().signum() < 0 || line.serviceFee().signum() < 0
                    || line.discount().compareTo(line.fare()) > 0) {
                throw invalid("Η προσφορά τιμής δεν αντιστοιχεί στο αίτημα κράτησης.");
            }
            BigDecimal computedFinal = line.fare().subtract(line.discount())
                    .add(line.portFee()).add(line.serviceFee());
            if (line.finalPrice().compareTo(computedFinal) != 0) {
                throw invalid("Η προσφορά τιμής δεν αντιστοιχεί στο αίτημα κράτησης.");
            }
            expectedTotal = expectedTotal.add(line.finalPrice());
        }
        for (int i = 0; i < vehicles.size(); i++) {
            VehicleRequest req = vehicles.get(i);
            PriceQuote.VehiclePrice line = quote.vehicles().get(i);
            if (req.category() != line.category() || !req.licensePlate().equals(line.licensePlate())
                    || line.fare().signum() < 0) {
                throw invalid("Η προσφορά τιμής δεν αντιστοιχεί στο αίτημα κράτησης.");
            }
            expectedTotal = expectedTotal.add(line.fare());
        }
        if (quote.totalAmount().compareTo(expectedTotal) != 0) {
            throw invalid("Η προσφορά τιμής δεν αντιστοιχεί στο αίτημα κράτησης.");
        }
    }

    /** Επιβεβαιωμένη κράτηση πριν το κλείσιμο του check-in, αλλιώς σφάλμα με τον δοσμένο λόγο. */
    private Booking findIssued(String bookingCode, Reason notAllowed) throws BookingException {
        Booking booking = find(bookingCode);
        booking.getTrip().refreshCheckIn(config);
        TripStatus trip = booking.getTrip().getStatus();
        // Σε ακυρωμένο δρομολόγιο η επιστροφή 100% γίνεται από τη ροή ακύρωσης δρομολογίου (BR-20).
        boolean closed = trip == TripStatus.CHECK_IN_CLOSED || trip == TripStatus.DEPARTED
                || trip == TripStatus.COMPLETED || trip == TripStatus.CANCELLED;
        if (booking.getStatus() != BookingStatus.CONFIRMED || closed) {
            throw new BookingException("Η ενέργεια επιτρέπεται μόνο σε επιβεβαιωμένη κράτηση ανοιχτού δρομολογίου πριν το check-in.",
                    notAllowed);
        }
        return booking;
    }

    private Booking find(String bookingCode) throws BookingException {
        if (bookingCode == null || bookingCode.isBlank()) {
            throw invalid("Λείπει ο κωδικός κράτησης.");
        }
        if (unresolved.containsKey(bookingCode)) {
            throw unresolvedError();
        }
        Booking booking = bookings.findById(bookingCode).orElse(null);
        if (booking == null || !tracking.containsKey(bookingCode)) {
            throw new BookingException("Άγνωστη κράτηση " + bookingCode + ".", Reason.BOOKING_NOT_FOUND);
        }
        return booking;
    }

    private Customer findCustomer(String username) throws BookingException {
        User user = users.findById(username).orElse(null);
        if (!(user instanceof Customer)) {
            throw invalid("Άγνωστος πελάτης " + username + ".");
        }
        return (Customer) user;
    }

    private static Ticket activeTicket(Booking booking, String number) throws BookingException {
        for (Ticket ticket : booking.getTickets()) {
            if (ticket.getTicketNumber().equals(number) && ticket.getStatus() == TicketStatus.ACTIVE) {
                return ticket;
            }
        }
        throw new BookingException("Άγνωστο ή ανενεργό εισιτήριο " + number + ".", Reason.TICKET_NOT_FOUND);
    }

    private static PassengerTicket passengerTicket(Booking booking, String number) throws BookingException {
        if (activeTicket(booking, number) instanceof PassengerTicket passenger) {
            return passenger;
        }
        throw new BookingException("Το εισιτήριο " + number + " δεν είναι επιβάτη.", Reason.TICKET_NOT_FOUND);
    }

    private static List<Ticket> active(Booking booking) {
        List<Ticket> active = new ArrayList<>();
        for (Ticket ticket : booking.getTickets()) {
            if (ticket.getStatus() == TicketStatus.ACTIVE) {
                active.add(ticket);
            }
        }
        return active;
    }

    /** Οι θέσεις που πιάνει το αίτημα: ολόκληρες καμπίνες, βρέφη χωρίς θέση, και τα οχήματα. */
    private static InventoryRequest inventoryOf(BookingRequest request) {
        Map<SeatCategory, Integer> nonCabinCounts = new LinkedHashMap<>();
        Map<SeatCategory, Integer> cabinOccupants = new LinkedHashMap<>();
        for (PassengerRequest p : request.passengers()) {
            if (p.category() == PassengerCategory.INFANT) {
                continue;
            }
            if (TariffPricingService.cabinBerths(p.seatCategory()) > 1) {
                cabinOccupants.merge(p.seatCategory(), 1, Integer::sum);
            } else {
                nonCabinCounts.merge(p.seatCategory(), 1, Integer::sum);
            }
        }
        Map<SeatCategory, Integer> counts = new LinkedHashMap<>(nonCabinCounts);
        cabinOccupants.forEach((category, occupants) -> {
            int berths = TariffPricingService.cabinBerths(category);
            counts.merge(category, (occupants + berths - 1) / berths, Integer::sum);
        });
        if (counts.isEmpty() && request.vehicles().isEmpty() && !request.passengers().isEmpty()) {
            counts.put(request.passengers().get(0).seatCategory(), 1);
        }
        List<SeatRequest> seats = new ArrayList<>();
        counts.forEach((category, count) -> seats.add(new SeatRequest(category, count)));
        return new InventoryRequest(seats, request.vehicles());
    }

    private static InventoryRequest inventoryOf(Booking booking) {
        return inventoryOf(active(booking)).orElseThrow();
    }

    /** Οι θέσεις των δοσμένων εισιτηρίων· κενό αν δεν μένει κανένα (πλήρης ακύρωση). */
    private static Optional<InventoryRequest> inventoryOf(List<Ticket> tickets) {
        return inventoryOf(tickets, PassengerTicket::getSeatCategory, PassengerTicket::getSeatNumber);
    }

    private static Optional<InventoryRequest> inventoryOf(List<Ticket> tickets,
            Function<PassengerTicket, SeatCategory> categoryOf,
            Function<PassengerTicket, String> cabinTagOf) {
        if (tickets.isEmpty()) {
            return Optional.empty();
        }
        Map<SeatCategory, Integer> counts = new LinkedHashMap<>();
        java.util.Set<String> countedCabins = new java.util.HashSet<>();
        for (Ticket t : tickets) {
            if (t instanceof PassengerTicket p) {
                if (p.getPassengerCategory() == PassengerCategory.INFANT) {
                    continue;
                }
                String cabinTag = cabinTagOf.apply(p);
                if (cabinTag != null && cabinTag.startsWith("CABIN_") && !countedCabins.add(cabinTag)) {
                    continue;
                }
                counts.merge(categoryOf.apply(p), 1, Integer::sum);
            }
        }
        List<VehicleRequest> vehicles = vehiclesOf(tickets);
        if (counts.isEmpty() && vehicles.isEmpty()) {
            for (Ticket t : tickets) {
                if (t instanceof PassengerTicket p) {
                    counts.put(categoryOf.apply(p), 1);
                    break;
                }
            }
        }
        List<SeatRequest> seats = new ArrayList<>();
        counts.forEach((category, count) -> seats.add(new SeatRequest(category, count)));
        return Optional.of(new InventoryRequest(seats, vehicles));
    }

    private static List<VehicleRequest> vehiclesOf(List<Ticket> tickets) {
        List<VehicleRequest> vehicles = new ArrayList<>();
        for (Ticket t : tickets) {
            if (t instanceof VehicleTicket v) {
                // Το απόθεμα μετρά μόνο κατηγορία οχήματος· ο οδηγός ελέγχθηκε ήδη στην κράτηση.
                vehicles.add(new VehicleRequest(v.getVehicleCategory(), v.getLicensePlate(), 0));
            }
        }
        return vehicles;
    }

    private static List<String> ticketNumbers(List<Ticket> tickets) {
        List<String> numbers = new ArrayList<>();
        for (Ticket ticket : tickets) {
            numbers.add(ticket.getTicketNumber());
        }
        return numbers;
    }

    /** Πόσοι χαρακτήρες άλλαξαν (απόσταση Levenshtein: προσθήκη, διαγραφή ή αλλαγή γράμματος). */
    static int charactersChanged(String from, String to) {
        int[] previous = new int[to.length() + 1];
        for (int j = 0; j <= to.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= from.length(); i++) {
            int[] current = new int[to.length() + 1];
            current[0] = i;
            for (int j = 1; j <= to.length(); j++) {
                int change = from.charAt(i - 1) == to.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + change);
            }
            previous = current;
        }
        return previous[to.length()];
    }

    private BookingSummary summary(Booking booking) {
        // Μετρούν μόνο τα ενεργά εισιτήρια: τα ακυρωμένα δεν ανήκουν πια στο σύνολο.
        int passengers = 0;
        BigDecimal total = BigDecimal.ZERO;
        for (Ticket ticket : active(booking)) {
            total = total.add(ticket.getFinalPrice());
            if (ticket instanceof PassengerTicket) {
                passengers++;
            }
        }
        return new BookingSummary(booking.getBookingCode(), booking.getStatus(), passengers, total, now());
    }

    private String newBookingCode() {
        String code;
        do {
            code = "BK" + nextBookingNumber++;
        } while (bookings.findById(code).isPresent());
        return code;
    }

    private static LocalDateTime now() {
        return SystemClock.getInstance().now();
    }

    private static BookingException expired() {
        return new BookingException("Η κράτηση έληξε· οι θέσεις αποδεσμεύτηκαν.", Reason.HOLD_EXPIRED);
    }

    private static BookingException invalid(String message) {
        return new BookingException(message, Reason.INVALID_REQUEST);
    }
}
