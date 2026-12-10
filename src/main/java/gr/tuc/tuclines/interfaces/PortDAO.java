package gr.tuc.tuclines.interfaces;

import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.network.Port;

/**
 * Αποθήκευση και ανάκτηση λιμανιών, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 */
public interface PortDAO {

    /** Επιστρέφει το λιμάνι με κωδικό {@code portCode}, αν υπάρχει. */
    Optional<Port> findById(String portCode);

    /** Επιστρέφει όλα τα λιμάνια με τη σειρά εισαγωγής. */
    List<Port> findAll();

    /** Αποθηκεύει ή αντικαθιστά το λιμάνι με κλειδί {@code portCode}. */
    void save(String portCode, Port port);

    /** Διαγράφει το λιμάνι με κωδικό {@code portCode}, αν υπάρχει. */
    void delete(String portCode);
}
