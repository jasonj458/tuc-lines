package gr.tuc.tuclines.controller;

import javax.swing.SwingUtilities;

import gr.tuc.tuclines.interfaces.BookingListener;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;

/**
 * Προσαρμογέας EDT για ακροατές κατάστασης κράτησης.
 * Όλες οι αλλαγές μπαίνουν στην ίδια ουρά, ακόμη και από το EDT.
 * Στο κλείσιμο της οθόνης κάνουμε detach και close στο EDT.
 */
public final class EdtBookingListener implements BookingListener, AutoCloseable {

    private volatile boolean closed;
    private final BookingListener delegate;

    public EdtBookingListener(BookingListener delegate) {
        if (delegate == null) {
            throw new IllegalArgumentException("delegate must not be null");
        }
        this.delegate = delegate;
    }

    @Override
    public void onBookingStatusChanged(Booking booking, BookingStatus previousStatus, BookingStatus newStatus) {
        if (!closed) {
            SwingUtilities.invokeLater(() -> {
                if (!closed) {
                    delegate.onBookingStatusChanged(booking, previousStatus, newStatus);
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
