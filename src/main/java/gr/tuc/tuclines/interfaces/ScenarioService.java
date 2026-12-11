package gr.tuc.tuclines.interfaces;

import java.time.LocalDate;
import java.util.List;

/**
 * Διαχείριση του σεναρίου και της εκτέλεσης στον mock server.
 *
 * <p>Η επιλογή σεναρίου καθαρίζει την τρέχουσα εκτέλεση, όπως και το
 * {@link #resetRun()}. Χρησιμοποιείται από τη διοίκηση και τα demos.</p>
 */
public interface ScenarioService {

    /**
     * Τα διαθέσιμα σενάρια του mock server.
     *
     * @return τα σενάρια, ποτέ {@code null}
     * @throws IntegrationException αν η υπηρεσία δεν απάντησε ή έστειλε άκυρο payload
     */
    List<ScenarioInfo> listScenarios() throws IntegrationException;

    /**
     * Επιλογή σεναρίου και ημέρας D+0· καθαρίζει την τρέχουσα εκτέλεση.
     *
     * @param scenarioId το αναγνωριστικό του σεναρίου
     * @param anchor     η ημέρα D+0 ή {@code null} για την προεπιλογή του σεναρίου
     * @throws IntegrationException αν η επιλογή απέτυχε
     */
    void selectScenario(String scenarioId, LocalDate anchor) throws IntegrationException;

    /**
     * Επιλογή σεναρίου με την προεπιλεγμένη ημέρα D+0.
     *
     * @param scenarioId το αναγνωριστικό του σεναρίου
     * @throws IntegrationException αν η επιλογή απέτυχε
     */
    default void selectScenario(String scenarioId) throws IntegrationException {
        selectScenario(scenarioId, null);
    }

    /**
     * Νέα εκτέλεση: καθαρίζει αιτήματα, αποτελέσματα, δηλώσεις και μετρητές σφαλμάτων.
     *
     * @throws IntegrationException αν η επαναφορά απέτυχε
     */
    void resetRun() throws IntegrationException;
}
