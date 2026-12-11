package gr.tuc.tuclines.integration.fake;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesEventSender;

/**
 * Fake {@link SalesEventSender} για tests χωρίς server.
 *
 * <p>Κρατά το τελικό περιεχόμενο του server ανά ID για έλεγχο και μπορεί να αποτύχει σκόπιμα μέσω
 * {@link #failWith(IntegrationException)}.</p>
 */
public class FakeSalesEventSender implements SalesEventSender {

    private final Map<String, AgencyRequestResult> postedResults = new LinkedHashMap<>();
    private final Map<String, SalesEvent> postedSalesEvents = new LinkedHashMap<>();
    private IntegrationException failure;

    @Override
    public synchronized void postResults(List<AgencyRequestResult> results) throws IntegrationException {
        Objects.requireNonNull(results, "results");
        checkFailure();
        for (var item : List.copyOf(results)) {
            postedResults.put(item.requestId(), item);
        }
    }

    @Override
    public synchronized void postSalesEvents(List<SalesEvent> events) throws IntegrationException {
        Objects.requireNonNull(events, "events");
        checkFailure();
        for (var item : List.copyOf(events)) {
            postedSalesEvents.putIfAbsent(item.eventId(), item);
        }
    }

    /** Ορίζει την επόμενη αποτυχία· {@code null} σημαίνει επιτυχία. */
    public synchronized void failWith(IntegrationException failure) {
        this.failure = failure;
    }

    /** Επαναφέρει το fake σε κατάσταση επιτυχίας. */
    public synchronized void clearFailure() {
        this.failure = null;
    }

    /** Τα αποτελέσματα που υποβλήθηκαν, με τη σειρά υποβολής. */
    public synchronized List<AgencyRequestResult> postedResults() {
        return List.copyOf(postedResults.values());
    }

    /** Οι δηλώσεις πωλήσεων που υποβλήθηκαν, με τη σειρά υποβολής. */
    public synchronized List<SalesEvent> postedSalesEvents() {
        return List.copyOf(postedSalesEvents.values());
    }

    /** Καθαρίζει το ιστορικό υποβολών. */
    public synchronized void clearPosted() {
        postedResults.clear();
        postedSalesEvents.clear();
    }

    /** Πετά την ορισμένη αποτυχία, αν υπάρχει. */
    protected synchronized void checkFailure() throws IntegrationException {
        if (failure != null) {
            throw failure;
        }
    }
}
