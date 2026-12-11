package gr.tuc.tuclines.integration.fake;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.ScenarioInfo;
import gr.tuc.tuclines.interfaces.ScenarioService;

/**
 * Fake {@link ScenarioService} για tests χωρίς server.
 *
 * <p>Κρατά το επιλεγμένο σενάριο, την ημέρα D+0 και το πλήθος των reset, ώστε
 * τα tests να ελέγχουν τις ενέργειες του GUI/προσομοίωσης.</p>
 */
public final class FakeScenarioService implements ScenarioService {

    private final List<ScenarioInfo> scenarios;
    private final List<String> selections = new ArrayList<>();
    private String selectedScenario;
    private LocalDate selectedAnchor;
    private int resetCount;
    private IntegrationException failure;

    /** Δύο σταθερά σενάρια: {@code demo} και {@code weather}. */
    public FakeScenarioService() {
        this(List.of(
                new ScenarioInfo("demo", "Βασικό σενάριο επίδειξης"),
                new ScenarioInfo("weather", "Σενάριο με απαγορευτικό απόπλου")));
    }

    /**
     * @param scenarios τα σενάρια που θα επιστρέφονται
     */
    public FakeScenarioService(List<ScenarioInfo> scenarios) {
        this.scenarios = List.copyOf(Objects.requireNonNull(scenarios, "scenarios"));
    }

    @Override
    public synchronized List<ScenarioInfo> listScenarios() throws IntegrationException {
        checkFailure();
        return scenarios;
    }

    @Override
    public synchronized void selectScenario(String scenarioId, LocalDate anchor) throws IntegrationException {
        Objects.requireNonNull(scenarioId, "scenarioId");
        if (scenarioId.isBlank()) {
            throw new IllegalArgumentException("Το scenarioId δεν μπορεί να είναι κενό");
        }
        checkFailure();
        this.selectedScenario = scenarioId;
        this.selectedAnchor = anchor;
        this.selections.add(scenarioId);
    }

    @Override
    public synchronized void resetRun() throws IntegrationException {
        checkFailure();
        // Το reset καθαρίζει δεδομένα εκτέλεσης· το επιλεγμένο σενάριο και το D+0 παραμένουν.
        this.resetCount++;
    }

    /** Ορίζει την επόμενη αποτυχία· {@code null} σημαίνει επιτυχία. */
    public synchronized void failWith(IntegrationException failure) {
        this.failure = failure;
    }

    /** Επαναφέρει το fake σε κατάσταση επιτυχίας. */
    public synchronized void clearFailure() {
        this.failure = null;
    }

    /** Το τελευταίο σενάριο που επιλέχθηκε, ή {@code null}. */
    public synchronized String selectedScenario() {
        return selectedScenario;
    }

    /** Η τελευταία ημέρα D+0, ή {@code null}. */
    public synchronized LocalDate selectedAnchor() {
        return selectedAnchor;
    }

    /** Όλα τα σενάρια που επιλέχθηκαν, με σειρά. */
    public synchronized List<String> selections() {
        return List.copyOf(selections);
    }

    /** Πόσες φορές κλήθηκε το {@link #resetRun()}. */
    public synchronized int resetCount() {
        return resetCount;
    }

    private void checkFailure() throws IntegrationException {
        if (failure != null) {
            throw failure;
        }
    }
}
