package gr.tuc.tuclines.interfaces;

import java.util.List;

/**
 * Αποστολή αποτελεσμάτων και δηλώσεων πωλήσεων στο Agency Service.
 *
 * <p>Για επαναποστολή, ο καλών μπορεί να αποθηκεύσει πρώτα
 * τις κλήσεις σε {@code PendingServiceCall} και να τις στείλει ξανά μετά από
 * προσωρινή αποτυχία. Οι υλοποιήσεις στέλνουν μία παρτίδα και ελέγχουν την απάντηση.
 * Επανάληψη με ίδιο requestId αντικαθιστά το αποτέλεσμα, ενώ ίδιο eventId
 * αγνοείται. Σε retry διατηρούμε τα αρχικά IDs. Άγνωστοι κωδικοί ή σφάλματα
 * ανά εγγραφή δεν συνιστούν επιτυχημένη αποστολή της παρτίδας.</p>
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
