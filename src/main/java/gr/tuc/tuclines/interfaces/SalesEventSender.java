package gr.tuc.tuclines.interfaces;

import java.util.List;

/**
 * Αποστολή αποτελεσμάτων και δηλώσεων πωλήσεων στο Agency Service.
 *
 * <p>Για επαναποστολή, ο καλών μπορεί να αποθηκεύσει πρώτα
 * τις κλήσεις σε {@code PendingServiceCall} και να τις στείλει ξανά μετά από
 * προσωρινή αποτυχία ({@link IntegrationException#isTransient()}).
 * Επανάληψη με ίδιο requestId αντικαθιστά το αποτέλεσμα, ενώ ίδιο eventId
 * αγνοείται. Σε retry διατηρούμε τα αρχικά IDs. Η απάντηση του server επιστρέφεται
 * ως report, ώστε ο καλών να ξεχωρίζει τα μόνιμα λάθη ανά εγγραφή.</p>
 */
public interface SalesEventSender {

    /**
     * Υποβολή αποτελεσμάτων επεξεργασίας αιτημάτων πρακτορείων.
     *
     * @param results τα αποτελέσματα προς υποβολή
     * @return η απάντηση του server (αποθηκευμένα, άγνωστα requestId, σφάλματα)
     * @throws IntegrationException αν η υποβολή απέτυχε
     */
    ResultsReport postResults(List<AgencyRequestResult> results) throws IntegrationException;

    /**
     * Δήλωση πωλήσεων και ακυρώσεων εκτός πρακτορείων (ιστότοπος, εκδοτήριο).
     *
     * @param events οι δηλώσεις προς υποβολή
     * @return η απάντηση του server (αποθηκευμένα, διπλότυπα, άγνωστα δρομολόγια)
     * @throws IntegrationException αν η υποβολή απέτυχε
     */
    SalesEventsReport postSalesEvents(List<SalesEvent> events) throws IntegrationException;
}
