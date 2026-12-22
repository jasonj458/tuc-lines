package gr.tuc.tuclines.model.booking;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Εισιτήριο μιας κράτησης (Σχ. 8.3). Αφηρημένη κλάση: υπάρχει μόνο ως
 * {@link PassengerTicket} ή {@link VehicleTicket}.
 *
 * Τιμή: finalPrice = fare - discountAmount + portFee + serviceFee.
 * Τα ποσά τα δίνει η τιμολόγηση μέσω {@link #setPrice}.
 */
public abstract class Ticket {

    private final String ticketNumber;
    private BigDecimal fare = BigDecimal.ZERO;
    private BigDecimal discountAmount = BigDecimal.ZERO;
    private BigDecimal portFee = BigDecimal.ZERO;
    private BigDecimal serviceFee = BigDecimal.ZERO;
    private BigDecimal finalPrice = BigDecimal.ZERO;
    private boolean checkedIn;
    private TicketStatus status = TicketStatus.ACTIVE;

    // Σύνθεση Booking 1 *-- 1..* Ticket: η κράτηση που το περιέχει.
    // Το ορίζει μόνο η Booking.addTicket(...).
    private Booking booking;

    protected Ticket(String ticketNumber) {
        this.ticketNumber = Objects.requireNonNull(ticketNumber, "ticketNumber is required");
    }

    /** Ορίζει τα ποσά του εισιτηρίου και υπολογίζει την τελική τιμή. */
    public void setPrice(BigDecimal fare, BigDecimal discountAmount, BigDecimal portFee, BigDecimal serviceFee) {
        Objects.requireNonNull(fare, "fare is required");
        Objects.requireNonNull(discountAmount, "discountAmount is required");
        Objects.requireNonNull(portFee, "portFee is required");
        Objects.requireNonNull(serviceFee, "serviceFee is required");
        // Κανένα ποσό δεν είναι αρνητικό και η έκπτωση δεν ξεπερνά το ναύλο.
        if (fare.signum() < 0 || discountAmount.signum() < 0 || portFee.signum() < 0 || serviceFee.signum() < 0) {
            throw new IllegalArgumentException("price components must not be negative");
        }
        if (discountAmount.compareTo(fare) > 0) {
            throw new IllegalArgumentException("discountAmount must not exceed fare");
        }
        this.fare = fare;
        this.discountAmount = discountAmount;
        this.portFee = portFee;
        this.serviceFee = serviceFee;
        this.finalPrice = fare.subtract(discountAmount).add(portFee).add(serviceFee);
        // Αν το εισιτήριο ανήκει ήδη σε κράτηση, το σύνολό της ενημερώνεται.
        if (booking != null) {
            booking.recalculateTotal();
        }
    }

    /** Check-in του επιβάτη ή του οχήματος. Μόνο για ενεργό εισιτήριο. */
    public void checkIn() {
        if (status != TicketStatus.ACTIVE) {
            throw new IllegalStateException("only an ACTIVE ticket can check in");
        }
        checkedIn = true;
    }

    /** Μετράει στη λίστα επιβίβασης: έκανε check-in και δεν λείπει τώρα. Οι υποκλάσεις προσθέτουν τον δικό τους όρο. */
    public boolean isPresent() {
        return checkedIn;
    }

    // Package-private: την κατάσταση την αλλάζει μόνο η Booking (ακύρωση, no-show).
    void setStatus(TicketStatus status) {
        this.status = Objects.requireNonNull(status, "status is required");
    }

    /** Επαναφορά αποθηκευμένης κατάστασης σε rollback αποτυχημένης συναλλαγής. */
    public void restoreStatus(TicketStatus status) {
        setStatus(status);
    }

    // Package-private: καλείται μόνο από Booking.addTicket(...).
    void setBooking(Booking booking) {
        this.booking = booking;
    }

    public String getTicketNumber() { return ticketNumber; }
    public BigDecimal getFare() { return fare; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getPortFee() { return portFee; }
    public BigDecimal getServiceFee() { return serviceFee; }
    public BigDecimal getFinalPrice() { return finalPrice; }
    public boolean isCheckedIn() { return checkedIn; }
    public TicketStatus getStatus() { return status; }
    public Booking getBooking() { return booking; }

    // Δύο εισιτήρια είναι ίδια όταν έχουν τον ίδιο αριθμό.
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        return ticketNumber.equals(((Ticket) o).ticketNumber);
    }

    @Override
    public int hashCode() {
        return ticketNumber.hashCode();
    }
}
