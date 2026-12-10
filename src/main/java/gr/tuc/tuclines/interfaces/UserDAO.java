package gr.tuc.tuclines.interfaces;

import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.users.User;

/**
 * Αποθήκευση και ανάκτηση χρηστών κάθε ρόλου, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 */
public interface UserDAO {

    /** Επιστρέφει τον χρήστη με όνομα {@code username}, αν υπάρχει. */
    Optional<User> findById(String username);

    /** Επιστρέφει όλους τους χρήστες με τη σειρά εισαγωγής. */
    List<User> findAll();

    /** Αποθηκεύει ή αντικαθιστά τον χρήστη με κλειδί {@code username}. */
    void save(String username, User user);

    /** Διαγράφει τον χρήστη με όνομα {@code username}, αν υπάρχει. */
    void delete(String username);
}
