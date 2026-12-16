package gr.tuc.tuclines.interfaces;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.network.Trip;

/**
 * Αποθήκευση και ανάκτηση δρομολογίων, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 *
 * <p>Το DAO είναι η μόνη πηγή αλήθειας για το ποια δρομολόγια υπάρχουν. Κάθε υλοποίηση
 * καλεί {@link gr.tuc.tuclines.model.network.Route#attachTrip} στο {@code save} και
 * {@link gr.tuc.tuclines.model.network.Route#removeTrip} στο {@code delete}, ώστε το
 * {@code Route.getTrips()} να συμφωνεί πάντα με το {@link #findByRouteAndDate}.
 */
public interface TripDAO {

    /** Επιστρέφει το δρομολόγιο με κωδικό {@code tripCode}, αν υπάρχει. */
    Optional<Trip> findById(String tripCode);

    /** Επιστρέφει όλα τα δρομολόγια με τη σειρά εισαγωγής. */
    List<Trip> findAll();

    /**
     * Αποθηκεύει ή αντικαθιστά το δρομολόγιο με κλειδί {@code tripCode} και το καταχωρίζει
     * στη γραμμή του.
     *
     * @throws IllegalArgumentException αν η γραμμή έχει ήδη άλλο δρομολόγιο με τον ίδιο κωδικό
     */
    void save(String tripCode, Trip trip);

    /**
     * Διαγράφει το δρομολόγιο με κωδικό {@code tripCode}, αν υπάρχει, και το αφαιρεί από τη
     * γραμμή του. Για ακύρωση χρησιμοποιείται {@code TripStatus.CANCELLED}, όχι διαγραφή.
     */
    void delete(String tripCode);

    /** Επιστρέφει τα δρομολόγια της γραμμής {@code routeCode} που αναχωρούν την {@code departureDate}. */
    List<Trip> findByRouteAndDate(String routeCode, LocalDate departureDate);
}
