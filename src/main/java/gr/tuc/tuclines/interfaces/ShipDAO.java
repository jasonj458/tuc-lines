package gr.tuc.tuclines.interfaces;

import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.network.Ship;

/**
 * Αποθήκευση και ανάκτηση πλοίων, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 */
public interface ShipDAO {

    /** Επιστρέφει το πλοίο με αναγνωριστικό {@code shipId}, αν υπάρχει. */
    Optional<Ship> findById(String shipId);

    /** Επιστρέφει όλα τα πλοία με τη σειρά εισαγωγής. */
    List<Ship> findAll();

    /**
     * Αποθηκεύει ή αντικαθιστά το πλοίο με κλειδί {@code shipId}.
     * Κάθε υλοποίηση καλεί πρώτα {@link Ship#validate()} (πολλαπλότητες {@code 1..*}).
     *
     * @throws IllegalStateException αν το πλοίο δεν έχει χωρητικότητα θέσεων ή οχημάτων
     */
    void save(String shipId, Ship ship);

    /** Διαγράφει το πλοίο με αναγνωριστικό {@code shipId}, αν υπάρχει. */
    void delete(String shipId);
}
