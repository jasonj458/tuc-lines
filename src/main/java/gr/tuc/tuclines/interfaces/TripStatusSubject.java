package gr.tuc.tuclines.interfaces;

import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

/**
 * Subject του Observer για αλλαγές κατάστασης δρομολογίου.
 * Διατηρεί ακροατές και τους ειδοποιεί όταν αλλάζει η κατάσταση δρομολογίου.
 */
public interface TripStatusSubject {

    /**
     * Καταχωρεί ακροατή για ενημερώσεις κατάστασης δρομολογίου.
     *
     * @param listener ο ακροατής
     */
    void attach(TripStatusListener listener);

    /**
     * Αποκαταχωρεί ακροατή από τις ενημερώσεις κατάστασης δρομολογίου.
     *
     * @param listener ο ακροατής
     */
    void detach(TripStatusListener listener);

    /**
     * Ειδοποιεί τους καταχωρημένους ακροατές για αλλαγή κατάστασης δρομολογίου.
     *
     * @param trip το δρομολόγιο που άλλαξε
     * @param previousStatus η προηγούμενη κατάσταση
     * @param newStatus η νέα κατάσταση
     */
    void notifyTripStatusChanged(Trip trip, TripStatus previousStatus, TripStatus newStatus);
}
