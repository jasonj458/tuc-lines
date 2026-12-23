package gr.tuc.tuclines.model.booking;

import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.UserAssociations;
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
    private volatile Customer customer;                       // Customer 0..1 -- 0..* Booking «makes» (xor Agency)
    private volatile Agency agency;                           // Agency 0..1 -- 0..* Booking «books» (xor Customer)
    private final List<Ticket> tickets = new ArrayList<>();   // Booking 1 *-- 1..* Ticket «contains»
    private final List<Payment> payments = new ArrayList<>(); // Booking 0..1 -- 0..* Payment «settled by»
    private DiscountRule promoCode;                           // Booking 0..* -- 0..1 DiscountRule «uses promo code»
    private boolean changeInProgress;                         // ακύρωση/αλλαγή σε εξέλιξη: το check-in περιμένει
    private volatile boolean paymentUnresolved;

    public Booking(String bookingCode, Trip trip, LocalDateTime createdAt, LocalDateTime expiresAt) {
        this.bookingCode = Objects.requireNonNull(bookingCode, "bookingCode is required");
        this.trip = Objects.requireNonNull(trip, "trip is required");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt is required");
        if (expiresAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("expiresAt must not be before createdAt");
        }
    }

    /** Επαναφέρει την αποθηκευμένη κατάσταση χωρίς να επανεκτελεί πληρωμή ή ακύρωση. */
    public static Booking restore(String code, Trip trip, LocalDateTime createdAt, LocalDateTime expiresAt,
            BookingStatus status) {
        var booking = new Booking(code, trip, createdAt, expiresAt);
        booking.status = Objects.requireNonNull(status);
        return booking;
    }

    /** Κατά τη φόρτωση, η κατάσταση του εισιτηρίου ανήκει ήδη στην αποθηκευμένη κράτηση. */
    public synchronized void restoreTicket(Ticket ticket, TicketStatus status, boolean checkedIn) {
        if (checkedIn) {
            ticket.checkIn();
        }
        ticket.setStatus(status);
        addTicket(ticket);
    }

    /** Προσθέτει εισιτήριο και ενημερώνει το συνολικό ποσό. */
    public synchronized void addTicket(Ticket ticket) {
        Objects.requireNonNull(ticket, "ticket is required");
        if (ticket.getBooking() != null) {
            throw new IllegalArgumentException("ticket already belongs to a booking");
        }
        for (Ticket existing : tickets) {
            if (existing.getTicketNumber().equals(ticket.getTicketNumber())) {
                throw new IllegalArgumentException("duplicate ticket number " + ticket.getTicketNumber());
            }
        }
        // Το όχημα χρειάζεται τον οδηγό του μέσα στην ίδια κράτηση: ο οδηγός προστίθεται πρώτος.
        if (ticket instanceof VehicleTicket && ((VehicleTicket) ticket).getDriver().getBooking() != this) {
            throw new IllegalArgumentException("the driver of the vehicle must be a ticket of this booking");
        }
        ticket.setBooking(this);
        tickets.add(ticket);
        recalculateTotal();
    }

    /** Καταγράφει μια κίνηση πληρωμής της κράτησης. */
    public synchronized void addPayment(Payment payment) {
        Objects.requireNonNull(payment, "payment is required");
        if (payment.getBooking() != null && payment.getBooking() != this) {
            throw new IllegalArgumentException("payment already belongs to another booking");
        }
        if (!payments.contains(payment)) {      // η ίδια πληρωμή δεν καταγράφεται δύο φορές
            payment.setBooking(this);
            payments.add(payment);
        }
    }

    /** Συνολικό ποσό = άθροισμα των τελικών τιμών των εισιτηρίων. */
    public synchronized void recalculateTotal() {
        BigDecimal sum = BigDecimal.ZERO;
        for (Ticket ticket : tickets) {
            sum = sum.add(ticket.getFinalPrice());
        }
        totalAmount = sum;
    }

    /** Αξία των μη ακυρωμένων εισιτηρίων (ACTIVE και NO_SHOW). */
    public synchronized BigDecimal getActiveAmount() {
        BigDecimal sum = BigDecimal.ZERO;
        for (Ticket ticket : tickets) {
            if (ticket.getStatus() != TicketStatus.CANCELLED) {
                sum = sum.add(ticket.getFinalPrice());
            }
        }
        return sum;
    }

    /** Καθαρή πληρωμή πελάτη (επιτυχείς χρεώσεις μείον επιτυχείς επιστροφές). */
    public synchronized BigDecimal getNetPaidAmount() {
        BigDecimal net = BigDecimal.ZERO;
        for (Payment payment : payments) {
            if (payment.getStatus() != TransactionStatus.SUCCEEDED) {
                continue;
            }
            if (payment.getTransactionType() == TransactionType.CHARGE) {
                net = net.add(payment.getAmount());
            } else if (payment.getTransactionType() == TransactionType.REFUND) {
                net = net.subtract(payment.getAmount());
            }
        }
        return net;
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
     * Η πληρωμή πρέπει να είναι CHARGE που πέτυχε (SUCCEEDED).
     *
     * Αν η κράτηση έχει ήδη λήξει, η πληρωμή καταγράφεται, η κατάσταση μένει
     * EXPIRED και επιστρέφεται false: ο καλών πρέπει να αντιλογίσει την πληρωμή
     * (EXPIRED: paymentSucceeded(p) / reversePayment(p), UC-32 · BR-021).
     *
     * @return true αν η κράτηση επιβεβαιώθηκε, false αν η πληρωμή πρέπει να αντιλογιστεί
     */
    public synchronized boolean confirmPayment(Payment payment) {
        Objects.requireNonNull(payment, "payment is required");
        if (payment.getTransactionType() != TransactionType.CHARGE
                || payment.getStatus() != TransactionStatus.SUCCEEDED) {
            throw new IllegalArgumentException("confirmPayment needs a SUCCEEDED CHARGE payment");
        }
        // Πρώτα ελέγχεται η κατάσταση, ώστε μια απορριπτέα κλήση να μην αλλάζει το ιστορικό πληρωμών.
        if (status != BookingStatus.EXPIRED) {
            requireStatus(BookingStatus.PENDING, "confirmPayment");
        }
        addPayment(payment);
        if (status == BookingStatus.EXPIRED) {
            return false;
        }
        if (isOverdue()) {
            status = BookingStatus.EXPIRED;     // η λήξη προηγείται της πληρωμής
            return false;
        }
        status = BookingStatus.CONFIRMED;
        return true;
    }

    /**
     * paymentFailed(): η κράτηση μένει PENDING ώστε ο πελάτης να ξαναδοκιμάσει (UC-10).
     * Η πληρωμή πρέπει να έχει αποτύχει (FAILED).
     */
    public synchronized void paymentFailed(Payment payment) {
        Objects.requireNonNull(payment, "payment is required");
        if (payment.getStatus() != TransactionStatus.FAILED) {
            throw new IllegalArgumentException("paymentFailed needs a FAILED payment");
        }
        requireStatus(BookingStatus.PENDING, "paymentFailed");
        addPayment(payment);
    }

    /**
     * issueRequest() πρακτορείου [now ≤ expiresAt]: PENDING → CONFIRMED (UC-31).
     * Το service ελέγχει πρώτα το πιστωτικό όριο και ότι η κράτηση δεν έχει λήξει
     * (isOverdue), και μόνο μετά χρεώνει το wallet και καλεί αυτή τη μέθοδο.
     *
     * @return true αν επιβεβαιώθηκε· false αν είχε λήξει (γίνεται EXPIRED και το
     *         service δεν πρέπει να χρεώσει το wallet)
     */
    public synchronized boolean confirmForAgency() {
        requireStatus(BookingStatus.PENDING, "confirmForAgency");
        if (isOverdue()) {
            status = BookingStatus.EXPIRED;
            return false;
        }
        status = BookingStatus.CONFIRMED;
        return true;
    }

    /**
     * when(now > expiresAt): PENDING → EXPIRED (UC-27).
     * Καλείται περιοδικά από την προσομοίωση (service #42), σε κάθε βήμα.
     *
     * @return true αν η κράτηση μόλις έληξε
     */
    public synchronized boolean expireIfOverdue() {
        if (status == BookingStatus.PENDING && isOverdue()) {
            status = BookingStatus.EXPIRED;
            return true;
        }
        return false;
    }

    /** Αποδέσμευση απλήρωτης κράτησης όταν ακυρώνεται το δρομολόγιο (FR-54 / FR-38). */
    public synchronized void expireOnTripCancellation() {
        requireStatus(BookingStatus.PENDING, "expireOnTripCancellation");
        status = BookingStatus.EXPIRED;
    }

    /** Κλείνει την προσωρινή κράτηση μετά τον αντιλογισμό μιας χρέωσης που δεν οδήγησε σε έκδοση. */
    public synchronized void expireAfterPaymentReversal() {
        requireStatus(BookingStatus.PENDING, "expireAfterPaymentReversal");
        status = BookingStatus.EXPIRED;
    }

    /** cancelBooking(): CONFIRMED → CANCELLED πριν το κλείσιμο check-in, όλα τα εισιτήρια CANCELLED (UC-08). */
    public synchronized void cancel() {
        requireStatus(BookingStatus.CONFIRMED, "cancel");
        requireCheckInOpen("cancel");
        cancelAllTickets();
    }

    /**
     * cancelTickets(tickets): ακυρώνει μέρος των εισιτηρίων πριν το κλείσιμο check-in (UC-08, UC-32).
     * Τα εισιτήρια πρέπει να είναι ενεργά και να ανήκουν σε αυτή την κράτηση.
     * Αν δεν μείνει κανένα ενεργό εισιτήριο: CONFIRMED → CANCELLED.
     */
    public synchronized void cancelTickets(List<Ticket> toCancel) {
        requireStatus(BookingStatus.CONFIRMED, "cancelTickets");
        requireCheckInOpen("cancelTickets");
        if (toCancel.isEmpty()) {
            throw new IllegalArgumentException("no tickets to cancel");
        }
        for (Ticket ticket : toCancel) {
            // == και όχι contains: το equals συγκρίνει μόνο αριθμούς, ενώ εδώ θέλουμε το ίδιο αντικείμενο.
            if (ticket.getBooking() != this) {
                throw new IllegalArgumentException("ticket " + ticket.getTicketNumber() + " is not in this booking");
            }
            if (ticket.getStatus() != TicketStatus.ACTIVE) {
                throw new IllegalStateException("ticket " + ticket.getTicketNumber() + " is already " + ticket.getStatus());
            }
            if (ticket.isCheckedIn()) {
                throw new IllegalStateException("ticket " + ticket.getTicketNumber() + " is already checked in");
            }
        }
        for (Ticket ticket : toCancel) {
            ticket.setStatus(TicketStatus.CANCELLED);
        }
        if (activeTickets().isEmpty()) {
            cancelAllTickets();     // και τα NO_SHOW που τυχόν έμειναν γίνονται CANCELLED
        }
    }

    /**
     * Οριστικοποιεί ακύρωση που ξεκίνησε έγκαιρα και η επιστροφή της επιβεβαιώθηκε κατά την ανάκτηση,
     * ακόμη κι αν στο μεταξύ έκλεισε το check-in ή ολοκληρώθηκε το δρομολόγιο.
     */
    public synchronized void completeApprovedCancellation(List<Ticket> toCancel) {
        if (status != BookingStatus.CONFIRMED && status != BookingStatus.COMPLETED) {
            throw new IllegalStateException(
                    "completeApprovedCancellation needs CONFIRMED or COMPLETED but booking " + bookingCode + " is " + status);
        }
        if (toCancel.isEmpty()) {
            throw new IllegalArgumentException("no tickets to cancel");
        }
        for (Ticket ticket : toCancel) {
            if (ticket.getBooking() != this) {
                throw new IllegalArgumentException("ticket " + ticket.getTicketNumber() + " is not in this booking");
            }
            if (ticket.getStatus() == TicketStatus.CANCELLED) {
                throw new IllegalStateException("ticket " + ticket.getTicketNumber() + " is already CANCELLED");
            }
            if (ticket.isCheckedIn()) {
                throw new IllegalStateException("ticket " + ticket.getTicketNumber() + " is already checked in");
            }
        }
        for (Ticket ticket : toCancel) {
            ticket.setStatus(TicketStatus.CANCELLED);
        }
        boolean allCancelled = true;
        for (Ticket ticket : tickets) {
            if (ticket.getStatus() != TicketStatus.CANCELLED) {
                allCancelled = false;
                break;
            }
        }
        if (allCancelled) {
            status = BookingStatus.CANCELLED;
        }
    }

    public boolean isPaymentUnresolved() {
        return paymentUnresolved;
    }

    public void setPaymentUnresolved(boolean paymentUnresolved) {
        this.paymentUnresolved = paymentUnresolved;
    }

    /**
     * beginChange(tickets): η υπηρεσία κρατήσεων ξεκινά ακύρωση ή αλλαγή. Επιστρέφει false αν κάποιο από τα
     * εισιτήρια έκανε ήδη check-in ή αν τρέχει ήδη άλλη αλλαγή. Όσο κρατά η αλλαγή, το check-in απορρίπτεται.
     */
    public synchronized boolean beginChange(List<? extends Ticket> affected) {
        if (changeInProgress || affected.stream().anyMatch(Ticket::isCheckedIn)) {
            return false;
        }
        changeInProgress = true;
        return true;
    }

    /** endChange(): τέλος της αλλαγής (καλείται πάντα σε finally). */
    public synchronized void endChange() { changeInProgress = false; }

    public synchronized boolean isChangeInProgress() { return changeInProgress; }

    /** tripCancelled(): CONFIRMED → CANCELLED, επιστροφή 100% από το service (UC-32 · BR-020). */
    public synchronized void tripCancelled() {
        requireStatus(BookingStatus.CONFIRMED, "tripCancelled");
        cancelAllTickets();
    }

    /** Επαναφορά αποθηκευμένης κατάστασης σε rollback αποτυχημένης συναλλαγής. */
    public synchronized void restoreStatus(BookingStatus previous) {
        this.status = Objects.requireNonNull(previous, "previous status");
    }

    /** tripCompleted(): CONFIRMED → COMPLETED. */
    public synchronized void tripCompleted() {
        requireStatus(BookingStatus.CONFIRMED, "tripCompleted");
        status = BookingStatus.COMPLETED;
    }

    /**
     * boardingListFinalized(): μένει CONFIRMED· τα ενεργά εισιτήρια χωρίς check-in,
     * ή με επιβάτη που βγήκε προσωρινά και δεν γύρισε, γίνονται NO_SHOW (UC-12 · BR-017). Επιτρέπεται μόνο όταν το check-in του
     * δρομολογίου έχει κλείσει.
     *
     * @return τα εισιτήρια που έγιναν NO_SHOW, για την επιστροφή λιμενικών τελών
     */
    public synchronized List<Ticket> boardingListFinalized() {
        requireStatus(BookingStatus.CONFIRMED, "boardingListFinalized");
        if (!isCheckInClosed()) {
            throw new IllegalStateException("check-in of trip " + trip.getTripCode() + " is not closed yet");
        }
        List<Ticket> noShows = new ArrayList<>();
        for (Ticket ticket : activeTickets()) {
            if (!ticket.isPresent()) {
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

    /** Το check-in έχει κλείσει όταν το δρομολόγιο είναι CHECK_IN_CLOSED ή πιο μπροστά στον κύκλο ζωής του. */
    private boolean isCheckInClosed() {
        switch (trip.getStatus()) {
            case CHECK_IN_CLOSED:
            case DEPARTED:
            case COMPLETED:
                return true;
            default:
                return false;
        }
    }

    private void requireCheckInOpen(String transition) {
        if (isCheckInClosed()) {
            throw new IllegalStateException(transition + " is not allowed after check-in closes");
        }
    }

    private void requireStatus(BookingStatus expected, String transition) {
        if (status != expected) {
            throw new IllegalStateException(
                    transition + " needs " + expected + " but booking " + bookingCode + " is " + status);
        }
    }

    private void cancelAllTickets() {
        for (Ticket ticket : tickets) {
            ticket.setStatus(TicketStatus.CANCELLED);   // και τα NO_SHOW: η ακυρωμένη κράτηση έχει μόνο CANCELLED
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
    public Customer getCustomer() { return customer; }
    public Agency getAgency() { return agency; }
    public DiscountRule getPromoCode() { return promoCode; }

    // Μόνο για ανάγνωση: προσθήκη γίνεται με addTicket / addPayment.
    public List<Ticket> getTickets() { return Collections.unmodifiableList(tickets); }
    public List<Payment> getPayments() { return Collections.unmodifiableList(payments); }

    // ---------------- Συσχέτιση πελάτη/πρακτορείου (Σχ. 8.2 xor) ----------------

    /** Called by {@link Customer#addBooking} while holding {@link UserAssociations#LOCK}. */
    public void assignCustomer(Customer newCustomer) {
        synchronized (UserAssociations.LOCK) {
            if (newCustomer == null) {
                customer = null;
                return;
            }
            if (agency != null) {
                throw new IllegalArgumentException("booking already belongs to an agency");
            }
            customer = newCustomer;
        }
    }

    /** Moves the booking between a customer and an agency atomically (exclusive-or). */
    public void moveTo(Customer newCustomer) {
        Objects.requireNonNull(newCustomer, "newCustomer");
        synchronized (UserAssociations.LOCK) {
            if (customer == newCustomer && agency == null) {
                return;
            }
            if (agency != null) {
                agency.detachBooking(this);
                agency = null;
            } else if (customer != null) {
                customer.detachBooking(this);
                customer = null;
            }
            newCustomer.addBooking(this);
        }
    }

    /** Moves the booking between a customer and an agency atomically (exclusive-or). */
    public void moveTo(Agency newAgency) {
        Objects.requireNonNull(newAgency, "newAgency");
        synchronized (UserAssociations.LOCK) {
            if (agency == newAgency && customer == null) {
                return;
            }
            if (customer != null) {
                customer.detachBooking(this);
                customer = null;
            } else if (agency != null) {
                agency.detachBooking(this);
                agency = null;
            }
            newAgency.addBooking(this);
        }
    }

    /** Called by {@link Agency#addBooking} while holding {@link UserAssociations#LOCK}. */
    public void assignAgency(Agency newAgency) {
        synchronized (UserAssociations.LOCK) {
            if (newAgency == null) {
                agency = null;
                return;
            }
            if (customer != null) {
                throw new IllegalArgumentException("booking already belongs to a customer");
            }
            agency = newAgency;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        return bookingCode.equals(((Booking) o).bookingCode);
    }

    @Override
    public int hashCode() {
        return bookingCode.hashCode();
    }
}
