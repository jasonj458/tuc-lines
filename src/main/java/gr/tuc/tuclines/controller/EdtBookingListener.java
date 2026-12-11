package gr.tuc.tuclines.controller;

import javax.swing.SwingUtilities;

import gr.tuc.tuclines.interfaces.BookingListener;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;

/**
 * Προσαρμογέας EDT για ακροατές κατάστασης κράτησης.
 * Κανόνας GUI: οι listeners του GUI δεν ενημερώνουν απευθείας Swing components
 * εκτός EDT. Όταν η ειδοποίηση έρχεται από άλλο thread (π.χ. simulation/service),
 * η κλήση προωθείται στο EDT μέσω {@link SwingUtilities#invokeLater(Runnable)}.
 */
public final class EdtBookingListener implements BookingListener {

    private final BookingListener delegate;

    public EdtBookingListener(BookingListener delegate) {
        if (delegate == null) {
            throw new IllegalArgumentException("delegate must not be null");
        }
        this.delegate = delegate;
    }

    @Override
    public void onBookingStatusChanged(Booking booking, BookingStatus previousStatus, BookingStatus newStatus) {
        if (SwingUtilities.isEventDispatchThread()) {
            delegate.onBookingStatusChanged(booking, previousStatus, newStatus);
            return;
        }
        SwingUtilities.invokeLater(() -> delegate.onBookingStatusChanged(booking, previousStatus, newStatus));
    }
}
