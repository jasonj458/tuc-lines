package gr.tuc.tuclines.controller;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.interfaces.Availability;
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
    private SwingWorker<List<Availability>, Void> activeSearch;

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
        boolean includeNextDay = view.isIncludeNextDay();
        view.showLoading();
        activeSearch = new SwingWorker<>() {
            @Override
            protected List<Availability> doInBackground() throws Exception {
                var codes = new java.util.LinkedHashSet<>(trips.findTripCodes(origin, destination, departureDate));
                if (includeNextDay) {
                    codes.addAll(trips.findTripCodes(origin, destination, departureDate.plusDays(1)));
                }
                var results = new ArrayList<Availability>();
                for (String code : codes) {
                    if (isCancelled()) {
                        break;
                    }
                    results.add(inventory.availability(code));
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
                    view.showResults(get(), departureDate);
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
