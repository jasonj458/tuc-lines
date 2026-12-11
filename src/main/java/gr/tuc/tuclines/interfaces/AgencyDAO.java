package gr.tuc.tuclines.interfaces;

import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.users.Agency;

/**
 * Αποθήκευση και ανάκτηση πρακτορείων, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 */
public interface AgencyDAO {

    /** Επιστρέφει το πρακτορείο με κωδικό {@code agencyCode}, αν υπάρχει. */
    Optional<Agency> findById(String agencyCode);

    /** Επιστρέφει όλα τα πρακτορεία με τη σειρά εισαγωγής. */
    List<Agency> findAll();

    /** Αποθηκεύει ή αντικαθιστά το πρακτορείο με κλειδί {@code agencyCode}. */
    void save(String agencyCode, Agency agency);

    /** Διαγράφει το πρακτορείο με κωδικό {@code agencyCode}, αν υπάρχει. */
    void delete(String agencyCode);
}
