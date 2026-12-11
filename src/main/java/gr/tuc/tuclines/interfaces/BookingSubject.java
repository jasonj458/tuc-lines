package gr.tuc.tuclines.interfaces;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;

/**
 * Subject του Observer για αλλαγές κατάστασης κράτησης.
 * Διατηρεί ακροατές και τους ειδοποιεί όταν αλλάζει η κατάσταση κράτησης.
 */
public interface BookingSubject {

    /**
     * Καταχωρεί ακροατή για ενημερώσεις κατάστασης κράτησης.
     *
     * @param listener ο ακροατής
     */
    void attach(BookingListener listener);

    /**
     * Αποκαταχωρεί ακροατή από τις ενημερώσεις κατάστασης κράτησης.
     *
     * @param listener ο ακροατής
     */
    void detach(BookingListener listener);

    /**
     * Ειδοποιεί τους καταχωρημένους ακροατές για αλλαγή κατάστασης κράτησης.
     *
     * @param booking η κράτηση που άλλαξε
     * @param previousStatus η προηγούμενη κατάσταση
     * @param newStatus η νέα κατάσταση
     */
    void notifyBookingStatusChanged(Booking booking, BookingStatus previousStatus, BookingStatus newStatus);
}
