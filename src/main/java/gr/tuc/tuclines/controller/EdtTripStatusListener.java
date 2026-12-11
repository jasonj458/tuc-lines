package gr.tuc.tuclines.controller;

import javax.swing.SwingUtilities;

import gr.tuc.tuclines.interfaces.TripStatusListener;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

/**
 * Προσαρμογέας EDT για ακροατές κατάστασης δρομολογίου.
 * Κανόνας GUI: οι listeners του GUI δεν ενημερώνουν απευθείας Swing components
 * εκτός EDT. Όταν η ειδοποίηση έρχεται από άλλο thread (π.χ. simulation/service),
 * η κλήση προωθείται στο EDT μέσω {@link SwingUtilities#invokeLater(Runnable)}.
 */
public final class EdtTripStatusListener implements TripStatusListener {

    private final TripStatusListener delegate;

    public EdtTripStatusListener(TripStatusListener delegate) {
        if (delegate == null) {
            throw new IllegalArgumentException("delegate must not be null");
        }
        this.delegate = delegate;
    }

    @Override
    public void onTripStatusChanged(Trip trip, TripStatus previousStatus, TripStatus newStatus) {
        if (SwingUtilities.isEventDispatchThread()) {
            delegate.onTripStatusChanged(trip, previousStatus, newStatus);
            return;
        }
        SwingUtilities.invokeLater(() -> delegate.onTripStatusChanged(trip, previousStatus, newStatus));
    }
}
