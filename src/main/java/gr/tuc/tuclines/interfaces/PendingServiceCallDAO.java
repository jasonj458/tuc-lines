package gr.tuc.tuclines.interfaces;

import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.operations.PendingServiceCall;

/**
 * Αποθήκευση και ανάκτηση εκκρεμών κλήσεων εξωτερικών υπηρεσιών (outbox), ανεξάρτητα από την τεχνολογία.
 */
public interface PendingServiceCallDAO {

    /** Επιστρέφει την εκκρεμή κλήση με αναγνωριστικό {@code callId}, αν υπάρχει. */
    Optional<PendingServiceCall> findById(String callId);

    /** Επιστρέφει όλες τις εκκρεμείς κλήσεις με τη σειρά εισαγωγής. */
    List<PendingServiceCall> findAll();

    /** Αποθηκεύει ή αντικαθιστά την εκκρεμή κλήση με κλειδί {@code callId}. */
    void save(String callId, PendingServiceCall call);

    /** Διαγράφει την εκκρεμή κλήση με αναγνωριστικό {@code callId}, αν υπάρχει. */
    void delete(String callId);
}
