package gr.tuc.tuclines.integration.fake;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.ResultsReport;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesEventSender;
import gr.tuc.tuclines.interfaces.SalesEventsReport;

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
    public synchronized ResultsReport postResults(List<AgencyRequestResult> results) throws IntegrationException {
        Objects.requireNonNull(results, "results");
        checkFailure();
        var batch = List.copyOf(results);
        for (var item : batch) {
            postedResults.put(item.requestId(), item);
        }
        return new ResultsReport(batch.size(), List.of(), List.of());
    }

    @Override
    public synchronized SalesEventsReport postSalesEvents(List<SalesEvent> events) throws IntegrationException {
        Objects.requireNonNull(events, "events");
        checkFailure();
        int stored = 0;
        List<String> duplicates = new ArrayList<>();
        for (var item : List.copyOf(events)) {
            if (postedSalesEvents.putIfAbsent(item.eventId(), item) == null) {
                stored++;
            } else {
                duplicates.add(item.eventId());
            }
        }
        return new SalesEventsReport(stored, duplicates, List.of());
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
