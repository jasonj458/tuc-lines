package gr.tuc.tuclines.controller;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.interfaces.InventoryService;
import gr.tuc.tuclines.interfaces.TripSearchService;
import gr.tuc.tuclines.interfaces.TripStatusSubject;
import gr.tuc.tuclines.view.TripSearchPanel;

/** Διαχειρίζεται την αναζήτηση και τον κύκλο ζωής της οθόνης στο EDT. */
public final class TripSearchController {
    private final TripSearchPanel view;
    private final TripSearchService trips;
    private final InventoryService inventory;
    private final TripStatusSubject statusEvents;
    private EdtTripStatusListener statusListener;
    private SwingWorker<List<TripSearchPanel.Result>, Void> activeSearch;

    public TripSearchController(TripSearchPanel view, TripSearchService trips,
            InventoryService inventory, TripStatusSubject statusEvents) {
        this.view = view;
        this.trips = trips;
        this.inventory = inventory;
        this.statusEvents = statusEvents;
    }

    public void open() {
        if (statusListener == null) {
            statusListener = new EdtTripStatusListener((trip, previous, current) -> view.showTripUpdate());
            statusEvents.attach(statusListener);
        }
    }

    public void close() {
        if (statusListener != null) {
            statusEvents.detach(statusListener);
            statusListener.close();
            statusListener = null;
        }
        var previousSearch = activeSearch;
        activeSearch = null;
        if (previousSearch != null) {
            previousSearch.cancel(true);
        }
        view.reset();
    }

    public void search(String origin, String destination, LocalDate departureDate) {
        if (statusListener == null || activeSearch != null) {
            return;
        }
        view.showLoading();
        activeSearch = new SwingWorker<>() {
            @Override
            protected List<TripSearchPanel.Result> doInBackground() throws Exception {
                var datesByTrip = new LinkedHashMap<String, LocalDate>();
                for (LocalDate day : List.of(departureDate, departureDate.plusDays(1))) {
                    for (String code : trips.findTripCodes(origin, destination, day)) {
                        datesByTrip.putIfAbsent(code, day);
                    }
                }
                var results = new ArrayList<TripSearchPanel.Result>();
                for (var entry : datesByTrip.entrySet()) {
                    if (isCancelled()) {
                        break;
                    }
                    results.add(view.result(inventory.availability(entry.getKey()), entry.getValue()));
                }
                return results;
            }

            @Override
            protected void done() {
                if (activeSearch != this) {
                    return;
                }
                activeSearch = null;
                try {
                    view.showSearchResults(get(), departureDate);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    view.showSearchError();
                } catch (ExecutionException failed) {
                    view.showSearchError();
                }
            }
        };
        activeSearch.execute();
    }
}
