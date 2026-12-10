package gr.tuc.tuclines.interfaces;

import java.util.List;

/**
 * Αποστολή αποτελεσμάτων και δηλώσεων πωλήσεων στο Agency Service.
 *
 * <p>Είναι το outbox κομμάτι της ενσωμάτωσης: ο καλών μπορεί να αποθηκεύσει πρώτα
 * τις κλήσεις σε {@code PendingServiceCall} και να τις στείλει ξανά όταν αυτές
 * πετύχουν. Οι υλοποιήσεις πρέπει να στέλνουν τα δεδομένα ως μία παρτίδα.</p>
 */
public interface SalesEventSender {

    /**
     * Υποβολή αποτελεσμάτων επεξεργασίας αιτημάτων πρακτορείων.
     *
     * @param results τα αποτελέσματα προς υποβολή
     * @throws IntegrationException αν η υποβολή απέτυχε
     */
    void postResults(List<AgencyRequestResult> results) throws IntegrationException;

    /**
     * Δήλωση πωλήσεων και ακυρώσεων εκτός πρακτορείων (ιστότοπος, εκδοτήριο).
     *
     * @param events οι δηλώσεις προς υποβολή
     * @throws IntegrationException αν η υποβολή απέτυχε
     */
    void postSalesEvents(List<SalesEvent> events) throws IntegrationException;
}
