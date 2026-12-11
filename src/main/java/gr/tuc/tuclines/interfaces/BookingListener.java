package gr.tuc.tuclines.interfaces;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;

/**
 * Ακροατής αλλαγών κατάστασης κράτησης (Observer).
 * Το GUI/Controller υλοποιεί το συμβόλαιο για να ενημερώνεται χωρίς να καλείται απευθείας από το model.
 */
public interface BookingListener {

    /**
     * Καλείται όταν αλλάξει η κατάσταση μιας κράτησης.
     *
     * @param booking η κράτηση που άλλαξε
     * @param previousStatus η προηγούμενη κατάσταση
     * @param newStatus η νέα κατάσταση
     */
    void onBookingStatusChanged(Booking booking, BookingStatus previousStatus, BookingStatus newStatus);
}
