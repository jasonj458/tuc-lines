package gr.tuc.tuclines.model.booking;

import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.simulation.SystemClock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Κράτηση (Σχ. 8.3). Νέα κράτηση ξεκινά PENDING.
 *
 * Οι μεταβάσεις κατάστασης ακολουθούν το state machine Booking.puml (Σχ. 8.6):
 *
 *   PENDING   --confirmPayment / confirmForAgency--> CONFIRMED
 *   PENDING   --expireIfOverdue------------------> EXPIRED
 *   CONFIRMED --cancel / cancelTickets / tripCancelled--> CANCELLED
 *   CONFIRMED --tripCompleted--------------------> COMPLETED
 *
 * Μη επιτρεπτή μετάβαση: IllegalStateException.
 * Το «τώρα» έρχεται πάντα από το SystemClock, όχι από LocalDateTime.now().
 * Οι ενέργειες γύρω από τη μετάβαση (δέσμευση θέσεων, επιστροφές χρημάτων,
 * ειδοποιήσεις) είναι δουλειά των services (#42), όχι της Booking.
 */
public class Booking {

    private final String bookingCode;
    private final LocalDateTime createdAt;
    private final LocalDateTime expiresAt;
    private BookingStatus status = BookingStatus.PENDING;
    private BigDecimal totalAmount = BigDecimal.ZERO;

    private final Trip trip;                                  // Trip 1 -- 0..* Booking «booked for»
    private final List<Ticket> tickets = new ArrayList<>();   // Booking 1 *-- 1..* Ticket «contains»
    private final List<Payment> payments = new ArrayList<>(); // Booking 0..1 -- 0..* Payment «settled by»
    private DiscountRule promoCode;                           // Booking 0..* -- 0..1 DiscountRule «uses promo code»

    public Booking(String bookingCode, Trip trip, LocalDateTime createdAt, LocalDateTime expiresAt) {
        this.bookingCode = Objects.requireNonNull(bookingCode, "bookingCode is required");
        this.trip = Objects.requireNonNull(trip, "trip is required");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt is required");
        if (expiresAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("expiresAt must not be before createdAt");
        }
    }

    /** Προσθέτει εισιτήριο και ενημερώνει το συνολικό ποσό. */
    public void addTicket(Ticket ticket) {
        Objects.requireNonNull(ticket, "ticket is required");
        if (ticket.getBooking() != null) {
            throw new IllegalArgumentException("ticket already belongs to a booking");
        }
        ticket.setBooking(this);
        tickets.add(ticket);
        recalculateTotal();
    }

    /** Καταγράφει μια κίνηση πληρωμής της κράτησης. */
    public void addPayment(Payment payment) {
        Objects.requireNonNull(payment, "payment is required");
        payment.setBooking(this);
        payments.add(payment);
    }

    /** Συνολικό ποσό = άθροισμα των τελικών τιμών των εισιτηρίων. */
    public void recalculateTotal() {
        BigDecimal sum = BigDecimal.ZERO;
        for (Ticket ticket : tickets) {
            sum = sum.add(ticket.getFinalPrice());
        }
        totalAmount = sum;
    }

    /** Πολλαπλότητα 1..*: μια κράτηση χωρίς εισιτήρια δεν είναι έγκυρη. */
    public void validate() {
        if (tickets.isEmpty()) {
            throw new IllegalStateException("booking " + bookingCode + " must contain at least one ticket");
        }
    }

    public void setPromoCode(DiscountRule promoCode) { this.promoCode = promoCode; }

    // ---------------- Μεταβάσεις κατάστασης (F2.6, Booking.puml) ----------------

    /**
     * paymentSucceeded(p) [now ≤ expiresAt]: PENDING → CONFIRMED (UC-10).
     *
     * Αν η κράτηση έχει ήδη λήξει, η πληρωμή καταγράφεται, η κατάσταση μένει
     * EXPIRED και επιστρέφεται false: ο καλών πρέπει να αντιλογίσει την πληρωμή
     * (EXPIRED: paymentSucceeded(p) / reversePayment(p), UC-32 · BR-021).
     *
     * @return true αν η κράτηση επιβεβαιώθηκε, false αν η πληρωμή πρέπει να αντιλογιστεί
     */
    public boolean confirmPayment(Payment payment) {
        addPayment(payment);
        if (status == BookingStatus.EXPIRED) {
            return false;
        }
        requireStatus(BookingStatus.PENDING, "confirmPayment");
        if (isOverdue()) {
            status = BookingStatus.EXPIRED;     // η λήξη προηγείται της πληρωμής
            return false;
        }
        status = BookingStatus.CONFIRMED;
        return true;
    }

    /**
     * paymentFailed(): η κράτηση μένει PENDING ώστε ο πελάτης να ξαναδοκιμάσει (UC-10).
     */
    public void paymentFailed(Payment payment) {
        requireStatus(BookingStatus.PENDING, "paymentFailed");
        addPayment(payment);
    }

    /**
     * issueRequest() πρακτορείου [now ≤ expiresAt]: PENDING → CONFIRMED (UC-31).
     * Ο έλεγχος πιστωτικού ορίου (currentDebt + ποσό ≤ creditLimit) και η χρέωση
     * του wallet γίνονται στο service πριν την κλήση, γιατί αφορούν το AgencyWallet.
     */
    public void confirmForAgency() {
        requireStatus(BookingStatus.PENDING, "confirmForAgency");
        if (isOverdue()) {
            throw new IllegalStateException("booking " + bookingCode + " has expired");
        }
        status = BookingStatus.CONFIRMED;
    }

    /**
     * when(now > expiresAt): PENDING → EXPIRED (UC-27).
     * Καλείται περιοδικά (π.χ. σε κάθε βήμα της προσομοίωσης).
     *
     * @return true αν η κράτηση μόλις έληξε
     */
    public boolean expireIfOverdue() {
        if (status == BookingStatus.PENDING && isOverdue()) {
            status = BookingStatus.EXPIRED;
            return true;
        }
        return false;
    }

    /** cancelBooking(): CONFIRMED → CANCELLED, όλα τα εισιτήρια CANCELLED (UC-08). */
    public void cancel() {
        requireStatus(BookingStatus.CONFIRMED, "cancel");
        cancelAllTickets();
    }

    /**
     * cancelTickets(tickets): ακυρώνει μέρος των εισιτηρίων (UC-08, UC-32).
     * Αν δεν μείνει κανένα ενεργό εισιτήριο: CONFIRMED → CANCELLED.
     */
    public void cancelTickets(List<Ticket> toCancel) {
        requireStatus(BookingStatus.CONFIRMED, "cancelTickets");
        for (Ticket ticket : toCancel) {
            if (!tickets.contains(ticket)) {
                throw new IllegalArgumentException("ticket " + ticket.getTicketNumber() + " is not in this booking");
            }
        }
        for (Ticket ticket : toCancel) {
            ticket.setStatus(TicketStatus.CANCELLED);
        }
        if (activeTickets().isEmpty()) {
            status = BookingStatus.CANCELLED;
        }
    }

    /** tripCancelled(): CONFIRMED → CANCELLED, επιστροφή 100% από το service (UC-32 · BR-020). */
    public void tripCancelled() {
        requireStatus(BookingStatus.CONFIRMED, "tripCancelled");
        cancelAllTickets();
    }

    /** tripCompleted(): CONFIRMED → COMPLETED. */
    public void tripCompleted() {
        requireStatus(BookingStatus.CONFIRMED, "tripCompleted");
        status = BookingStatus.COMPLETED;
    }

    /**
     * boardingListFinalized(): μένει CONFIRMED· τα ενεργά εισιτήρια χωρίς check-in
     * γίνονται NO_SHOW (UC-12 · BR-017).
     *
     * @return τα εισιτήρια που έγιναν NO_SHOW, για την επιστροφή λιμενικών τελών
     */
    public List<Ticket> boardingListFinalized() {
        requireStatus(BookingStatus.CONFIRMED, "boardingListFinalized");
        List<Ticket> noShows = new ArrayList<>();
        for (Ticket ticket : activeTickets()) {
            if (!ticket.isCheckedIn()) {
                ticket.setStatus(TicketStatus.NO_SHOW);
                noShows.add(ticket);
            }
        }
        return noShows;
    }

    // ---------------- Βοηθητικές ----------------

    /** now > expiresAt, με το «τώρα» του κοινού ρολογιού. */
    private boolean isOverdue() {
        return SystemClock.getInstance().now().isAfter(expiresAt);
    }

    private void requireStatus(BookingStatus expected, String transition) {
        if (status != expected) {
            throw new IllegalStateException(
                    transition + " needs " + expected + " but booking " + bookingCode + " is " + status);
        }
    }

    private void cancelAllTickets() {
        for (Ticket ticket : tickets) {
            ticket.setStatus(TicketStatus.CANCELLED);
        }
        status = BookingStatus.CANCELLED;
    }

    private List<Ticket> activeTickets() {
        List<Ticket> active = new ArrayList<>();
        for (Ticket ticket : tickets) {
            if (ticket.getStatus() == TicketStatus.ACTIVE) {
                active.add(ticket);
            }
        }
        return active;
    }

    // ---------------- Getters ----------------

    public String getBookingCode() { return bookingCode; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public BookingStatus getStatus() { return status; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public Trip getTrip() { return trip; }
    public DiscountRule getPromoCode() { return promoCode; }

    // Μόνο για ανάγνωση: προσθήκη γίνεται με addTicket / addPayment.
    public List<Ticket> getTickets() { return Collections.unmodifiableList(tickets); }
    public List<Payment> getPayments() { return Collections.unmodifiableList(payments); }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Booking)) return false;
        return bookingCode.equals(((Booking) o).bookingCode);
    }

    @Override
    public int hashCode() {
        return bookingCode.hashCode();
    }
}
