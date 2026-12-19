package gr.tuc.tuclines.model.booking;

import gr.tuc.tuclines.model.network.Trip;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Κράτηση (Σχ. 8.3). Νέα κράτηση ξεκινά PENDING.
 * Οι αλλαγές κατάστασης γίνονται στο F2.6 (Booking.puml).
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
