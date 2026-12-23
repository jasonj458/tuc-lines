package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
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

    /** Αποθηκεύει write-ahead πρόθεση πριν από τις υπόλοιπες εγγραφές της κίνησης. */
    default void saveIntent(AgencyCommitIntent intent) { }

    /** Εκκρεμείς προθέσεις που δεν έχουν ακόμα ολοκληρωθεί. */
    default List<AgencyCommitIntent> intents() {
        return List.of();
    }

    /** Διαγράφει ολοκληρωμένη ή αντισταθμισμένη πρόθεση. */
    default void deleteIntent(String intentId) { }

    /**
     * Οφειλή wallet που καταγράφηκε όταν το αίτημα αποθηκεύτηκε ως {@code RECEIVED}
     * πριν από την κίνηση. Κενό αν δεν υπάρχει τέτοιο write-ahead.
     */
    default Optional<BigDecimal> commitWalletBefore(String requestId) {
        return Optional.empty();
    }

    default void completeIntent(String intentId) {
        deleteIntent(intentId);
    }

    /** Καταγεγραμμένες κινήσεις του wallet, ανεξάρτητα από το outbox. */
    default List<AgencyCommitIntent> walletHistory() {
        return List.of();
    }

    default Optional<AgencyRequestResult> findResult(String requestId) {
        return Optional.empty();
    }

    /** Διαγράφει το αίτημα με αναγνωριστικό {@code requestId}, αν υπάρχει. */
    void delete(String requestId);
}
