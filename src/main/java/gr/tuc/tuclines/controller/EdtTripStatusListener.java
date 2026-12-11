package gr.tuc.tuclines.controller;

import javax.swing.SwingUtilities;

import gr.tuc.tuclines.interfaces.TripStatusListener;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

/**
 * Προσαρμογέας EDT για ακροατές κατάστασης δρομολογίου.
 * Όλες οι αλλαγές μπαίνουν στην ίδια ουρά, ακόμη και από το EDT.
 * Στο κλείσιμο της οθόνης κάνουμε detach και close στο EDT.
 */
public final class EdtTripStatusListener implements TripStatusListener, AutoCloseable {

    private volatile boolean closed;
    private final TripStatusListener delegate;

    public EdtTripStatusListener(TripStatusListener delegate) {
        if (delegate == null) {
            throw new IllegalArgumentException("delegate must not be null");
        }
        this.delegate = delegate;
    }

    @Override
    public void onTripStatusChanged(Trip trip, TripStatus previousStatus, TripStatus newStatus) {
        if (!closed) {
            SwingUtilities.invokeLater(() -> {
                if (!closed) {
                    delegate.onTripStatusChanged(trip, previousStatus, newStatus);
                }
            });
        }
    }

    /** Αγνοεί και τις ειδοποιήσεις που περιμένουν ακόμη στην ουρά. */
    @Override
    public void close() {
        closed = true;
    }
}
