package gr.tuc.tuclines.interfaces;

import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

/**
 * Ακροατής αλλαγών κατάστασης δρομολογίου (Observer).
 * Το GUI/Controller υλοποιεί το συμβόλαιο για να ενημερώνεται χωρίς να καλείται απευθείας από το model.
 */
public interface TripStatusListener {

    /**
     * Καλείται όταν αλλάξει η κατάσταση ενός δρομολογίου.
     *
     * @param trip το δρομολόγιο που άλλαξε
     * @param previousStatus η προηγούμενη κατάσταση
     * @param newStatus η νέα κατάσταση
     */
    void onTripStatusChanged(Trip trip, TripStatus previousStatus, TripStatus newStatus);
}
