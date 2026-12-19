package gr.tuc.tuclines.service.stub;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import gr.tuc.tuclines.interfaces.BookingConfirmation;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.BookingSummary;
import gr.tuc.tuclines.interfaces.CancellationQuote;
import gr.tuc.tuclines.interfaces.Hold;
import gr.tuc.tuclines.interfaces.InventoryRequest;
import gr.tuc.tuclines.interfaces.InventoryService;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentReceipt;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PaymentService;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.PriceDifference;
import gr.tuc.tuclines.interfaces.PriceQuote;
import gr.tuc.tuclines.interfaces.PricingRequest;
import gr.tuc.tuclines.interfaces.PricingService;
import gr.tuc.tuclines.interfaces.RefundReceipt;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.interfaces.SeatRequest;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/**
 * {@link BookingService} stub που συνδυάζει inventory, pricing και payment.
 *
 * <p>Τοπικό απόθεμα και σταθερό τιμολόγιο F1. Η επιστροφή είναι 90%.
 * Οι πλήρεις κανόνες τιμολόγησης και ακυρώσεων ανήκουν στις επόμενες φάσεις.</p>
 */
public final class StubBookingService implements BookingService {

    private static final int MAX_PASSENGERS = 9;
    private static final BigDecimal REFUND_RATE = new BigDecimal("0.90");
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final InventoryService inventory;
    private final PricingService pricing;
    private final PaymentService payments;
    private final Clock clock;

    private record Pending(PendingBooking booking, BookingRequest request) {}

    private record Passenger(PassengerRequest details, BigDecimal amount) {
        SeatCategory category() {
            return details.seatCategory();
        }

        PassengerRequest with(String name, SeatCategory category) {
            return new PassengerRequest(name, details.dateOfBirth(), details.category(),
                    category, details.discountDocumentNumber(), details.specialNeeds());
        }
    }

    private record TripPricing(String tripCode, String routeCode, LocalDate departureDate, String promoCode) {
        PricingRequest forPassenger(PassengerRequest passenger) {
            return new PricingRequest(tripCode, routeCode, departureDate, List.of(passenger), List.of(), promoCode);
        }
    }

    private record Vehicle(VehicleRequest request, String driverTicket, BigDecimal amount) {}

    private static final class Issued {
        final String holdId;
        final PaymentMethodType method;
        final TripPricing tripPricing;
        BigDecimal cancelledTotal = ZERO;
        final Map<String, Passenger> people = new LinkedHashMap<>();
        final Map<String, Vehicle> vehicles = new LinkedHashMap<>();

        Issued(String holdId, PaymentMethodType method, TripPricing tripPricing) {
            this.holdId = holdId;
            this.method = method;
            this.tripPricing = tripPricing;
        }

        Issued(Issued source) {
            this(source.holdId, source.method, source.tripPricing);
            people.putAll(source.people);
            vehicles.putAll(source.vehicles);
            cancelledTotal = source.cancelledTotal;
        }

        List<String> numbers() {
            List<String> numbers = new ArrayList<>(people.keySet());
            numbers.addAll(vehicles.keySet());
            return numbers;
        }

        BigDecimal total() {
            BigDecimal total = ZERO;
            for (Passenger p : people.values()) {
                total = total.add(p.amount());
            }
            for (Vehicle v : vehicles.values()) {
                total = total.add(v.amount());
            }
            return total;
        }

        Optional<InventoryRequest> inventory() throws BookingException {
            if (people.isEmpty() && vehicles.isEmpty()) {
                return Optional.empty();
            }
            List<String> ids = new ArrayList<>(people.keySet());
            List<VehicleRequest> garage = new ArrayList<>();
            for (Vehicle vehicle : vehicles.values()) {
                int driver = ids.indexOf(vehicle.driverTicket());
                if (driver < 0) {
                    throw new BookingException("Το όχημα χρειάζεται οδηγό.",
                            BookingException.Reason.NOT_CANCELLABLE);
                }
                var v = vehicle.request();
                garage.add(new VehicleRequest(v.category(), v.licensePlate(), driver));
            }
            return Optional.of(new InventoryRequest(people.values().stream()
                    .map(p -> new SeatRequest(p.category(), 1)).toList(), garage));
        }
    }

    private final Map<String, Pending> pending = new LinkedHashMap<>();
    private final Map<String, Issued> confirmed = new LinkedHashMap<>();

    // Αβέβαιη απάντηση: δεν επαναλαμβάνουμε οικονομική πράξη χωρίς συμφωνία με τον πάροχο.
    private final Map<String, UUID> unresolved = new LinkedHashMap<>();

    private int bookingSequence;
    private int ticketSequence;

    /** Δημιουργεί το stub με τα υπόλοιπα stubs και το ρολόι του συστήματος. */
    public StubBookingService() {
        this(new StubInventoryService(), new StubPricingService(), new StubPaymentService(),
                Clock.systemDefaultZone());
    }

    /**
     * Δημιουργεί το stub με δεδομένες υπηρεσίες και το ρολόι του συστήματος.
     *
     * @param inventory η υπηρεσία αποθέματος
     * @param pricing   η υπηρεσία τιμολόγησης
     * @param payments  η υπηρεσία πληρωμών
     */
    public StubBookingService(InventoryService inventory, PricingService pricing, PaymentService payments) {
        this(inventory, pricing, payments, Clock.systemDefaultZone());
    }

    /**
     * Δημιουργεί το stub με δεδομένες υπηρεσίες και ρολόι, για ντετερμινιστικά tests.
     *
     * @param inventory η υπηρεσία αποθέματος
     * @param pricing   η υπηρεσία τιμολόγησης
     * @param payments  η υπηρεσία πληρωμών
     * @param clock     το ρολόι για τις χρονοσημάνσεις
     */
    public StubBookingService(
            InventoryService inventory,
            PricingService pricing,
            PaymentService payments,
            Clock clock) {
        this.inventory = Objects.requireNonNull(inventory, "inventory");
        this.pricing = Objects.requireNonNull(pricing, "pricing");
        this.payments = Objects.requireNonNull(payments, "payments");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public synchronized PendingBooking createBooking(BookingRequest request) throws BookingException {
        if (request == null) {
            throw invalid("Λείπει η κράτηση.");
        }
        if (request.passengers().size() > MAX_PASSENGERS) {
            throw new BookingException("Για 10 ή περισσότερους επιβάτες απαιτείται ομαδική κράτηση.",
                    BookingException.Reason.GROUP_LIMIT_EXCEEDED);
        }
        PricingRequest input = new PricingRequest(request.tripCode(), request.routeCode(),
                request.departureDate(), request.passengers(), request.vehicles(), request.promoCode());
        PassengerValidator.validate(input);
        PriceQuote quote = pricing.quote(input);
        validateQuote(input, quote);
        if (LocalDateTime.now(clock).isAfter(quote.validUntil())) {
            throw expired();
        }
        Hold hold = inventory.hold(request.tripCode(), toInventoryRequest(request), quote.validUntil());
        String code = "B" + (++bookingSequence);
        var booking = new PendingBooking(code, request.customerUsername(), hold, quote);
        pending.put(code, new Pending(booking, request));
        return booking;
    }

    private static void validateQuote(PricingRequest input, PriceQuote quote) throws BookingException {
        if (quote == null || quote.passengers().size() != input.passengers().size()
                || quote.vehicles().size() != input.vehicles().size()) {
            throw invalid("Ελλιπής προσφορά.");
        }
        BigDecimal total = ZERO;
        for (int i = 0; i < input.passengers().size(); i++) {
            var line = quote.passengers().get(i);
            var p = input.passengers().get(i);
            if (!line.fullName().equals(p.fullName()) || line.seatCategory() != p.seatCategory()
                    || line.finalPrice().signum() < 0 || line.finalPrice().stripTrailingZeros().scale() > 2) {
                throw invalid("Λανθασμένη τιμή επιβάτη.");
            }
            total = total.add(line.finalPrice());
        }
        for (int i = 0; i < input.vehicles().size(); i++) {
            var line = quote.vehicles().get(i);
            var v = input.vehicles().get(i);
            if (!line.licensePlate().equals(v.licensePlate()) || line.category() != v.category()
                    || line.fare().signum() < 0 || line.fare().stripTrailingZeros().scale() > 2) {
                throw invalid("Λανθασμένη τιμή οχήματος.");
            }
            total = total.add(line.fare());
        }
        if (total.signum() <= 0 || total.compareTo(quote.totalAmount()) != 0) {
            throw invalid("Λανθασμένο σύνολο προσφοράς.");
        }
    }

    @Override
    public synchronized BookingConfirmation confirmBooking(String code, PaymentRequest payment)
            throws BookingException {
        requireText(code, "bookingCode");
        checkPaymentState(code);
        Pending entry = pending.get(code);
        if (entry == null) {
            if (confirmed.containsKey(code)) {
                throw new BookingException("Έχει ήδη εκδοθεί.", BookingException.Reason.ALREADY_ISSUED);
            }
            throw notFound();
        }
        PendingBooking booking = entry.booking();
        PriceQuote quote = booking.quote();
        Hold hold = booking.hold();
        if (hasExpired(booking)) {
            releasePending(code, entry);
            throw expired();
        }
        if (payment == null || !code.equals(payment.bookingCode())
                || payment.amount().compareTo(quote.totalAmount()) != 0) {
            throw invalid("Η πληρωμή δεν αντιστοιχεί στην κράτηση.");
        }
        try {
            inventory.settle(hold.holdId(), Optional.of(toInventoryRequest(entry.request())), () -> {
                if (hasExpired(booking)) {
                    throw expired();
                }
                charge(payment, booking);
            });
        } catch (BookingException failure) {
            if (failure.reason() == BookingException.Reason.HOLD_EXPIRED
                    || (failure.reason() == BookingException.Reason.HOLD_NOT_FOUND && hasExpired(booking))) {
                releasePending(code, entry);
                throw expired();
            }
            throw failure;
        }
        BookingRequest request = entry.request();
        var trip = new TripPricing(request.tripCode(), request.routeCode(), request.departureDate(), request.promoCode());
        Issued issued = new Issued(hold.holdId(), payment.method(), trip);
        for (int i = 0; i < quote.passengers().size(); i++) {
            issued.people.put("T" + (++ticketSequence),
                    new Passenger(request.passengers().get(i), quote.passengers().get(i).finalPrice()));
        }
        List<String> people = issued.numbers();
        for (int i = 0; i < quote.vehicles().size(); i++) {
            VehicleRequest v = entry.request().vehicles().get(i);
            issued.vehicles.put("T" + (++ticketSequence), new Vehicle(v,
                    people.get(v.driverPassengerIndex()), quote.vehicles().get(i).fare()));
        }
        pending.remove(code);
        confirmed.put(code, issued);
        return new BookingConfirmation(code, BookingStatus.CONFIRMED, issued.numbers(),
                issued.total(), LocalDateTime.now(clock));
    }

    @Override
    public synchronized CancellationQuote cancelBooking(String code, List<String> numbers)
            throws BookingException {
        requireText(code, "bookingCode");
        checkPaymentState(code);
        if (numbers == null) {
            throw invalid("Λείπει η λίστα εισιτηρίων.");
        }
        var selected = new HashSet<String>();
        for (String id : numbers) {
            requireText(id, "ticketNumber");
            if (!selected.add(id)) {
                throw invalid("Διπλό εισιτήριο.");
            }
        }
        Pending entry = pending.get(code);
        if (entry != null) {
            if (!selected.isEmpty()) {
                throw invalid("Δεν έχουν εκδοθεί εισιτήρια.");
            }
            releasePending(code, entry);
            return new CancellationQuote(code, ZERO, ZERO, "Αποδέσμευση χωρίς επιστροφή.");
        }
        Issued current = requireConfirmed(code);
        Issued next = new Issued(current);
        if (selected.isEmpty()) {
            selected.addAll(current.numbers());
        }
        for (String id : selected) {
            if (next.people.remove(id) == null && next.vehicles.remove(id) == null) {
                throw unknownTicket();
            }
        }
        BigDecimal share = current.total().subtract(next.total());
        next.cancelledTotal = current.cancelledTotal.add(share);
        BigDecimal refund = refundable(next.cancelledTotal).subtract(refundable(current.cancelledTotal));
        inventory.settle(current.holdId, next.inventory(), () -> {
            if (refund.signum() > 0) {
                refund(new RefundRequest(code, refund, "Ακύρωση εισιτηρίων"));
            }
        });
        if (next.people.isEmpty()) {
            confirmed.remove(code);
        } else {
            confirmed.put(code, next);
        }
        return new CancellationQuote(code, refund, share.subtract(refund),
                "Stub: επιστροφή 90% της αξίας των ακυρωμένων εισιτηρίων.");
    }

    private static BigDecimal refundable(BigDecimal cancelledTotal) {
        return cancelledTotal.multiply(REFUND_RATE).setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public synchronized BookingSummary renamePassenger(String code, String id, String name)
            throws BookingException {
        requireText(name, "newFullName");
        Passenger p = passenger(code, id);
        Issued issued = confirmed.get(code);
        issued.people.put(id, new Passenger(p.with(name.strip(), p.category()), p.amount()));
        return summary(code, issued);
    }

    @Override
    public synchronized PriceDifference quoteCategoryChange(String code, String id, SeatCategory category)
            throws BookingException {
        if (category == null) {
            throw invalid("Λείπει η νέα κατηγορία.");
        }
        Passenger p = passenger(code, id);
        if (p.category() == category) {
            return new PriceDifference(code, id, category, ZERO);
        }
        TripPricing trip = confirmed.get(code).tripPricing;
        BigDecimal price = pricing.quoteCategoryPrice(
                trip.forPassenger(p.with(p.details().fullName(), category)));
        if (price == null || price.signum() < 0 || price.stripTrailingZeros().scale() > 2) {
            throw invalid("Μη έγκυρη τιμή αλλαγής κατηγορίας.");
        }
        return new PriceDifference(code, id, category, price.subtract(p.amount()));
    }

    @Override
    public synchronized BookingSummary changeCategory(PriceDifference acceptedQuote) throws BookingException {
        if (acceptedQuote == null) {
            throw invalid("Λείπει η επιβεβαιωμένη διαφορά τιμής.");
        }
        String code = acceptedQuote.bookingCode();
        String id = acceptedQuote.ticketNumber();
        SeatCategory category = acceptedQuote.requestedCategory();
        BigDecimal due = quoteCategoryChange(code, id, category).amountDue();
        if (due.compareTo(acceptedQuote.amountDue()) != 0) {
            throw new BookingException("Η διαφορά τιμής άλλαξε και χρειάζεται νέα επιβεβαίωση.",
                    BookingException.Reason.PRICE_CHANGED);
        }
        Issued current = confirmed.get(code);
        Passenger p = current.people.get(id);
        if (category == p.category()) {
            return summary(code, current);
        }
        Issued next = new Issued(current);
        next.people.put(id, new Passenger(p.with(p.details().fullName(), category), p.amount().add(due)));
        inventory.settle(current.holdId, next.inventory(), () -> {
            if (due.signum() > 0) {
                charge(new PaymentRequest(code, due, current.method), null);
            } else if (due.signum() < 0) {
                refund(new RefundRequest(code, due.negate(), "Αλλαγή κατηγορίας"));
            }
        });
        confirmed.put(code, next);
        return summary(code, next);
    }

    private boolean hasExpired(PendingBooking booking) {
        return isAfterDeadline(booking, LocalDateTime.now(clock));
    }

    private static boolean isAfterDeadline(PendingBooking booking, LocalDateTime time) {
        return time.isAfter(booking.hold().expiresAt()) || time.isAfter(booking.quote().validUntil());
    }

    private static BookingException expired() {
        return new BookingException("Έληξε η δέσμευση ή η τιμή.", BookingException.Reason.HOLD_EXPIRED);
    }

    private void releasePending(String code, Pending entry) throws BookingException {
        try {
            inventory.release(entry.booking().hold().holdId());
        } catch (BookingException failure) {
            if (failure.reason() != BookingException.Reason.HOLD_NOT_FOUND || !hasExpired(entry.booking())) {
                throw failure;
            }
        }
        pending.remove(code);
    }

    private void charge(PaymentRequest request, PendingBooking booking) throws BookingException {
        UUID attempt = UUID.randomUUID();
        PaymentReceipt receipt;
        try {
            receipt = payments.charge(request, attempt);
        } catch (BookingException failure) {
            throw paymentFailure(request.bookingCode(), attempt, failure);
        } catch (RuntimeException failure) {
            throw markUnresolved(request.bookingCode(), attempt, failure);
        }
        if (receipt == null || !request.bookingCode().equals(receipt.bookingCode())
                || request.amount().compareTo(receipt.amount()) != 0
                || request.method() != receipt.method()
                || (receipt.status() == TransactionStatus.SUCCEEDED && booking != null
                        && (receipt.paidAt().isBefore(booking.hold().createdAt())
                                || isAfterDeadline(booking, receipt.paidAt())))) {
            throw markUnresolved(request.bookingCode(), attempt, null);
        }
        acceptStatus(request.bookingCode(), attempt, receipt.transactionId(), receipt.status());
    }

    private void refund(RefundRequest request) throws BookingException {
        UUID attempt = UUID.randomUUID();
        RefundReceipt receipt;
        try {
            receipt = payments.refund(request, attempt);
        } catch (BookingException failure) {
            throw paymentFailure(request.bookingCode(), attempt, failure);
        } catch (RuntimeException failure) {
            throw markUnresolved(request.bookingCode(), attempt, failure);
        }
        if (receipt == null || !request.bookingCode().equals(receipt.bookingCode())
                || request.amount().compareTo(receipt.amount()) != 0) {
            throw markUnresolved(request.bookingCode(), attempt, null);
        }
        acceptStatus(request.bookingCode(), attempt, receipt.transactionId(), receipt.status());
    }

    private void acceptStatus(String code, UUID attempt, String transactionId, TransactionStatus status)
            throws BookingException {
        if (status == TransactionStatus.FAILED) {
            throw new BookingException("Απόρριψη συναλλαγής.", BookingException.Reason.PAYMENT_FAILED);
        }
        if (status == TransactionStatus.PENDING || transactionId.isBlank()) {
            throw markUnresolved(code, attempt, null);
        }
    }

    private BookingException paymentFailure(String code, UUID attempt, BookingException failure) {
        if (failure.reason() == BookingException.Reason.PAYMENT_FAILED) {
            return failure;
        }
        return markUnresolved(code, attempt, failure);
    }

    private BookingException markUnresolved(String code, UUID attempt, Throwable cause) {
        unresolved.put(code, attempt);
        return new BookingException("Απαιτείται έλεγχος της συναλλαγής πριν από νέα ενέργεια.",
                BookingException.Reason.PAYMENT_UNRESOLVED, cause);
    }

    /**
     * Επιτρέπει νέα προσπάθεια αφού ο πάροχος επιβεβαιώσει απόρριψη ή αντιλογισμό.
     * Μια επιτυχής χρέωση που δεν οριστικοποιήθηκε πρέπει πρώτα να αντιλογιστεί.
     */
    @Override
    public synchronized void reconcilePayment(String code) throws BookingException {
        requireText(code, "bookingCode");
        UUID attempt = unresolved.get(code);
        if (attempt == null) {
            return;
        }
        if (!payments.hasNoPaymentEffect(attempt)) {
            throw unresolvedPayment();
        }
        unresolved.remove(code);
    }

    private void checkPaymentState(String code) throws BookingException {
        if (unresolved.containsKey(code)) {
            throw unresolvedPayment();
        }
    }

    private static BookingException unresolvedPayment() {
        return new BookingException("Απαιτείται έλεγχος της συναλλαγής πριν από νέα ενέργεια.",
                BookingException.Reason.PAYMENT_UNRESOLVED);
    }

    private Issued requireConfirmed(String code) throws BookingException {
        requireText(code, "bookingCode");
        checkPaymentState(code);
        if (pending.containsKey(code)) {
            throw new BookingException("Δεν έχει εκδοθεί.", BookingException.Reason.NOT_MODIFIABLE);
        }
        Issued issued = confirmed.get(code);
        if (issued == null) {
            throw notFound();
        }
        return issued;
    }

    private Passenger passenger(String code, String id) throws BookingException {
        requireText(id, "ticketNumber");
        Passenger p = requireConfirmed(code).people.get(id);
        if (p == null) {
            throw unknownTicket();
        }
        return p;
    }

    private static BookingException unknownTicket() {
        return new BookingException("Άγνωστο εισιτήριο για την ενέργεια.", BookingException.Reason.TICKET_NOT_FOUND);
    }

    private static BookingException notFound() {
        return new BookingException("Άγνωστη κράτηση.", BookingException.Reason.BOOKING_NOT_FOUND);
    }

    private BookingSummary summary(String code, Issued issued) {
        return new BookingSummary(code, BookingStatus.CONFIRMED, issued.people.size(),
                issued.total(), LocalDateTime.now(clock));
    }

    private static InventoryRequest toInventoryRequest(BookingRequest request) {
        Map<SeatCategory, Integer> counts = new LinkedHashMap<>();
        for (PassengerRequest passenger : request.passengers()) {
            counts.merge(passenger.seatCategory(), 1, Integer::sum);
        }
        List<SeatRequest> seats = new ArrayList<>();
        counts.forEach((category, count) -> seats.add(new SeatRequest(category, count)));
        return new InventoryRequest(seats, request.vehicles());
    }

    private static void requireText(String value, String name) throws BookingException {
        if (value == null || value.isBlank()) {
            throw invalid("Το πεδίο " + name + " είναι υποχρεωτικό.");
        }
    }

    private static BookingException invalid(String message) {
        return new BookingException(message, BookingException.Reason.INVALID_REQUEST);
    }
}
