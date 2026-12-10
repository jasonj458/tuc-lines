package gr.tuc.tuclines.integration.fake;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesEventSender;

/**
 * Fake {@link SalesEventSender} για tests χωρίς server.
 *
 * <p>Κρατά ό,τι του στάλθηκε για έλεγχο και μπορεί να αποτύχει σκόπιμα μέσω
 * {@link #failWith(IntegrationException)}.</p>
 */
public class FakeSalesEventSender implements SalesEventSender {

    private final List<AgencyRequestResult> postedResults = new ArrayList<>();
    private final List<SalesEvent> postedSalesEvents = new ArrayList<>();
    private IntegrationException failure;

    @Override
    public void postResults(List<AgencyRequestResult> results) throws IntegrationException {
        Objects.requireNonNull(results, "results");
        checkFailure();
        postedResults.addAll(results);
    }

    @Override
    public void postSalesEvents(List<SalesEvent> events) throws IntegrationException {
        Objects.requireNonNull(events, "events");
        checkFailure();
        postedSalesEvents.addAll(events);
    }

    /** Ορίζει την επόμενη αποτυχία· {@code null} σημαίνει επιτυχία. */
    public void failWith(IntegrationException failure) {
        this.failure = failure;
    }

    /** Επαναφέρει το fake σε κατάσταση επιτυχίας. */
    public void clearFailure() {
        this.failure = null;
    }

    /** Τα αποτελέσματα που υποβλήθηκαν, με τη σειρά υποβολής. */
    public List<AgencyRequestResult> postedResults() {
        return List.copyOf(postedResults);
    }

    /** Οι δηλώσεις πωλήσεων που υποβλήθηκαν, με τη σειρά υποβολής. */
    public List<SalesEvent> postedSalesEvents() {
        return List.copyOf(postedSalesEvents);
    }

    /** Καθαρίζει το ιστορικό υποβολών. */
    public void clearPosted() {
        postedResults.clear();
        postedSalesEvents.clear();
    }

    /** Πετά την ορισμένη αποτυχία, αν υπάρχει. */
    protected void checkFailure() throws IntegrationException {
        if (failure != null) {
            throw failure;
        }
    }
}
