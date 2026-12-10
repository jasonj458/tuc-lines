package gr.tuc.tuclines.service.stub;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PaymentService;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.PriceDifference;
import gr.tuc.tuclines.interfaces.PriceQuote;
import gr.tuc.tuclines.interfaces.PricingRequest;
import gr.tuc.tuclines.interfaces.PricingService;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.interfaces.SeatRequest;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.network.SeatCategory;

/**
 * {@link BookingService} stub που συνδυάζει inventory, pricing και payment.
 *
 * <p>Κρατά μόνο τον κύκλο ζωής (εκκρεμεί, εκδόθηκε) και τους αριθμούς εισιτηρίων.
 * Η επιστροφή είναι σταθερό 90% του ακυρωμένου μεριδίου και η αλλαγή κατηγορίας
 * έχει σταθερή διαφορά 25,00€· το stub δεν αποθηκεύει ονόματα επιβατών ούτε κινεί
 * χρήματα για τροποποιήσεις. Οι πραγματικοί κανόνες BR-017–BR-019 ανήκουν στο L5.</p>
 */
public final class StubBookingService implements BookingService {

    private static final BigDecimal REFUND_RATE = new BigDecimal("0.90");
    private static final BigDecimal CATEGORY_CHANGE_FEE = new BigDecimal("25.00");
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final InventoryService inventory;
    private final PricingService pricing;
    private final PaymentService payments;
    private final Clock clock;

    private final Map<String, PendingBooking> pending = new LinkedHashMap<>();
    private final Map<String, BookingConfirmation> confirmed = new LinkedHashMap<>();
    private final Map<String, BookingRequest> requests = new LinkedHashMap<>();
    private final Map<String, Map<String, SeatCategory>> ticketCategories = new LinkedHashMap<>();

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
    public PendingBooking createBooking(BookingRequest request) throws BookingException {
        if (request == null) {
            throw invalid("Το αίτημα κράτησης είναι υποχρεωτικό.");
        }
        Hold hold = inventory.hold(request.tripCode(), toInventoryRequest(request));
        PriceQuote quote = pricing.quote(toPricingRequest(request));
        synchronized (this) {
            String bookingCode = "B" + (++bookingSequence);
            PendingBooking booking = new PendingBooking(
                    bookingCode, request.customerUsername(), hold, quote);
            pending.put(bookingCode, booking);
            requests.put(bookingCode, request);
            return booking;
        }
    }

    @Override
    public BookingConfirmation confirmBooking(String bookingCode, PaymentRequest payment) throws BookingException {
        requireText(bookingCode, "bookingCode");
        if (payment == null) {
            throw invalid("Το αίτημα πληρωμής είναι υποχρεωτικό.");
        }
        synchronized (this) {
            PendingBooking booking = pending.get(bookingCode);
            if (booking == null) {
                if (confirmed.containsKey(bookingCode)) {
                    throw new BookingException("Η κράτηση έχει ήδη εκδοθεί: " + bookingCode,
                            BookingException.Reason.ALREADY_ISSUED);
                }
                throw new BookingException("Άγνωστη κράτηση: " + bookingCode,
                        BookingException.Reason.BOOKING_NOT_FOUND);
            }
            if (!payment.bookingCode().equals(bookingCode)) {
                throw invalid("Το αίτημα πληρωμής αφορά άλλη κράτηση.");
            }
            if (payment.amount().compareTo(booking.quote().totalAmount()) != 0) {
                throw invalid("Το ποσό πληρωμής δεν ταιριάζει με την κλειδωμένη τιμή.");
            }

            payments.charge(new PaymentRequest(
                    bookingCode, booking.quote().totalAmount(), payment.method()));

            List<String> ticketNumbers = new ArrayList<>();
            Map<String, SeatCategory> categories = new LinkedHashMap<>();
            for (PassengerRequest passenger : requests.get(bookingCode).passengers()) {
                String ticketNumber = "T" + (++ticketSequence);
                ticketNumbers.add(ticketNumber);
                categories.put(ticketNumber, passenger.seatCategory());
            }

            BookingConfirmation confirmation = new BookingConfirmation(
                    bookingCode,
                    BookingStatus.CONFIRMED,
                    ticketNumbers,
                    booking.quote().totalAmount(),
                    LocalDateTime.now(clock));
            pending.remove(bookingCode);
            confirmed.put(bookingCode, confirmation);
            ticketCategories.put(bookingCode, categories);
            return confirmation;
        }
    }

    @Override
    public CancellationQuote cancelBooking(String bookingCode, List<String> ticketNumbers)
            throws BookingException {
        requireText(bookingCode, "bookingCode");
        List<String> toCancel = ticketNumbers == null ? List.of() : List.copyOf(ticketNumbers);
        synchronized (this) {
            PendingBooking booking = pending.remove(bookingCode);
            if (booking != null) {
                inventory.release(booking.hold().holdId());
                requests.remove(bookingCode);
                return new CancellationQuote(bookingCode, ZERO, ZERO,
                        "Μη πληρωμένη κράτηση: αποδεσμεύτηκαν οι θέσεις.");
            }

            BookingConfirmation confirmation = confirmed.get(bookingCode);
            if (confirmation == null) {
                throw new BookingException("Άγνωστη κράτηση: " + bookingCode,
                        BookingException.Reason.BOOKING_NOT_FOUND);
            }

            List<String> allTickets = confirmation.ticketNumbers();
            List<String> canceled = toCancel.isEmpty() ? allTickets : toCancel;
            for (String ticketNumber : canceled) {
                if (!allTickets.contains(ticketNumber)) {
                    throw new BookingException("Άγνωστο εισιτήριο: " + ticketNumber,
                            BookingException.Reason.TICKET_NOT_FOUND);
                }
            }

            int ticketCount = allTickets.size();
            int canceledCount = canceled.size();
            BigDecimal canceledShare = confirmation.totalAmount()
                    .multiply(BigDecimal.valueOf(canceledCount))
                    .divide(BigDecimal.valueOf(ticketCount), 2, RoundingMode.HALF_UP);
            BigDecimal refund = canceledShare.multiply(REFUND_RATE)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal retained = canceledShare.subtract(refund);

            if (refund.signum() > 0) {
                payments.refund(new RefundRequest(
                        bookingCode, refund, "Ακύρωση κράτησης"));
            }

            if (canceledCount == ticketCount) {
                confirmed.remove(bookingCode);
                ticketCategories.remove(bookingCode);
                requests.remove(bookingCode);
            } else {
                List<String> remaining = new ArrayList<>(allTickets);
                remaining.removeAll(canceled);
                Map<String, SeatCategory> categories = ticketCategories.get(bookingCode);
                for (String ticketNumber : canceled) {
                    categories.remove(ticketNumber);
                }
                confirmed.put(bookingCode, new BookingConfirmation(
                        bookingCode,
                        BookingStatus.CONFIRMED,
                        remaining,
                        confirmation.totalAmount().subtract(canceledShare),
                        LocalDateTime.now(clock)));
            }

            return new CancellationQuote(bookingCode, refund, retained,
                    "Stub: επιστροφή 90% στο ακυρωμένο μερίδιο.");
        }
    }

    @Override
    public BookingSummary renamePassenger(String bookingCode, String ticketNumber, String newFullName)
            throws BookingException {
        requireText(bookingCode, "bookingCode");
        requireText(ticketNumber, "ticketNumber");
        requireText(newFullName, "newFullName");
        synchronized (this) {
            BookingConfirmation confirmation = requireConfirmed(bookingCode);
            requireTicket(confirmation, ticketNumber);
            return summary(confirmation);
        }
    }

    @Override
    public PriceDifference quoteCategoryChange(String bookingCode, String ticketNumber,
            SeatCategory newCategory) throws BookingException {
        requireText(bookingCode, "bookingCode");
        requireText(ticketNumber, "ticketNumber");
        if (newCategory == null) {
            throw invalid("Η νέα κατηγορία θέσης είναι υποχρεωτική.");
        }
        synchronized (this) {
            BookingConfirmation confirmation = requireConfirmed(bookingCode);
            requireTicket(confirmation, ticketNumber);
            SeatCategory current = ticketCategories.get(bookingCode).get(ticketNumber);
            BigDecimal amountDue = current == newCategory ? ZERO : CATEGORY_CHANGE_FEE;
            return new PriceDifference(bookingCode, ticketNumber, newCategory, amountDue);
        }
    }

    @Override
    public BookingSummary changeCategory(String bookingCode, String ticketNumber, SeatCategory newCategory)
            throws BookingException {
        requireText(bookingCode, "bookingCode");
        requireText(ticketNumber, "ticketNumber");
        if (newCategory == null) {
            throw invalid("Η νέα κατηγορία θέσης είναι υποχρεωτική.");
        }
        synchronized (this) {
            BookingConfirmation confirmation = requireConfirmed(bookingCode);
            requireTicket(confirmation, ticketNumber);
            ticketCategories.get(bookingCode).put(ticketNumber, newCategory);
            return summary(confirmation);
        }
    }

    private BookingConfirmation requireConfirmed(String bookingCode) throws BookingException {
        BookingConfirmation confirmation = confirmed.get(bookingCode);
        if (confirmation != null) {
            return confirmation;
        }
        if (pending.containsKey(bookingCode)) {
            throw new BookingException("Η κράτηση δεν έχει εκδοθεί ακόμα: " + bookingCode,
                    BookingException.Reason.NOT_MODIFIABLE);
        }
        throw new BookingException("Άγνωστη κράτηση: " + bookingCode,
                BookingException.Reason.BOOKING_NOT_FOUND);
    }

    private static void requireTicket(BookingConfirmation confirmation, String ticketNumber)
            throws BookingException {
        if (!confirmation.ticketNumbers().contains(ticketNumber)) {
            throw new BookingException("Άγνωστο εισιτήριο: " + ticketNumber,
                    BookingException.Reason.TICKET_NOT_FOUND);
        }
    }

    private BookingSummary summary(BookingConfirmation confirmation) {
        return new BookingSummary(
                confirmation.bookingCode(),
                confirmation.status(),
                confirmation.ticketNumbers().size(),
                confirmation.totalAmount(),
                LocalDateTime.now(clock));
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

    private static PricingRequest toPricingRequest(BookingRequest request) {
        return new PricingRequest(
                request.tripCode(),
                request.routeCode(),
                request.departureDate(),
                request.passengers(),
                request.vehicles(),
                request.promoCode());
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
