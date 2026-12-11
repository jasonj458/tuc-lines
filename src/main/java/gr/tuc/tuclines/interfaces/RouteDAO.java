package gr.tuc.tuclines.interfaces;

import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.network.Route;

/**
 * Αποθήκευση και ανάκτηση γραμμών, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 */
public interface RouteDAO {

    /** Επιστρέφει τη γραμμή με κωδικό {@code routeCode}, αν υπάρχει. */
    Optional<Route> findById(String routeCode);

    /** Επιστρέφει όλες τις γραμμές με τη σειρά εισαγωγής. */
    List<Route> findAll();

    /** Αποθηκεύει ή αντικαθιστά τη γραμμή με κλειδί {@code routeCode}. */
    void save(String routeCode, Route route);

    /** Διαγράφει τη γραμμή με κωδικό {@code routeCode}, αν υπάρχει. */
    void delete(String routeCode);
}
