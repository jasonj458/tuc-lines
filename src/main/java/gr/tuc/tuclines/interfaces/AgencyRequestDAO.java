package gr.tuc.tuclines.interfaces;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.users.AgencyRequest;

/**
 * Αποθήκευση και ανάκτηση αιτημάτων πρακτορείων, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 */
public interface AgencyRequestDAO {

    /** Επιστρέφει το αίτημα με αναγνωριστικό {@code requestId}, αν υπάρχει. */
    Optional<AgencyRequest> findById(String requestId);

    /** Επιστρέφει όλα τα αιτήματα με τη σειρά εισαγωγής. */
    List<AgencyRequest> findAll();

    /** Αποθηκεύει ή αντικαθιστά το αίτημα με κλειδί {@code requestId}. */
    void save(String requestId, AgencyRequest request);

    default void saveWithResult(AgencyRequest request, AgencyRequestResult result, boolean posted) {
        save(request.getRequestId(), request);
    }

    default List<AgencyRequestResult> pendingResults() {
        return List.of();
    }

    default void markResultsPosted(Collection<String> requestIds) { }

    /** Διαγράφει το αίτημα με αναγνωριστικό {@code requestId}, αν υπάρχει. */
    void delete(String requestId);
}
