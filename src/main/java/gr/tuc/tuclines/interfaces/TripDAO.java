package gr.tuc.tuclines.interfaces;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.network.Trip;

/**
 * Αποθήκευση και ανάκτηση δρομολογίων, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 */
public interface TripDAO {

    /** Επιστρέφει το δρομολόγιο με κωδικό {@code tripCode}, αν υπάρχει. */
    Optional<Trip> findById(String tripCode);

    /** Επιστρέφει όλα τα δρομολόγια με τη σειρά εισαγωγής. */
    List<Trip> findAll();

    /**
     * Αποθηκεύει το δρομολόγιο με κλειδί {@code tripCode}, ή ενημερώνει το ίδιο αντικείμενο
     * αν έχει ήδη αποθηκευτεί. Ο κωδικός δρομολογίου είναι μοναδικός σε όλο το σύστημα.
     *
     * @throws IllegalArgumentException αν {@code tripCode} ≠ {@code trip.getTripCode()}
     * @throws IllegalStateException αν υπάρχει ήδη άλλο δρομολόγιο με τον ίδιο κωδικό
     */
    void save(String tripCode, Trip trip);

    /** Διαγράφει το δρομολόγιο με κωδικό {@code tripCode}, αν υπάρχει. */
    void delete(String tripCode);

    /** Επιστρέφει τα δρομολόγια της γραμμής {@code routeCode} που αναχωρούν την {@code departureDate}. */
    List<Trip> findByRouteAndDate(String routeCode, LocalDate departureDate);
}
