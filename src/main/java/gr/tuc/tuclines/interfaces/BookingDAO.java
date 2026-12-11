package gr.tuc.tuclines.interfaces;

import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.booking.Booking;

/**
 * Αποθήκευση και ανάκτηση κρατήσεων, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 */
public interface BookingDAO {

    /** Επιστρέφει την κράτηση με κωδικό {@code bookingCode}, αν υπάρχει. */
    Optional<Booking> findById(String bookingCode);

    /** Επιστρέφει όλες τις κρατήσεις με τη σειρά εισαγωγής. */
    List<Booking> findAll();

    /** Αποθηκεύει ή αντικαθιστά την κράτηση με κλειδί {@code bookingCode}. */
    void save(String bookingCode, Booking booking);

    /** Διαγράφει την κράτηση με κωδικό {@code bookingCode}, αν υπάρχει. */
    void delete(String bookingCode);
}
