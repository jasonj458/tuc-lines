package gr.tuc.tuclines.service;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.users.Admin;

/**
 * Ακύρωση ενός δρομολογίου από τον διαχειριστή, με αιτιολογία (FR-54, BR-020).
 *
 * <p>Το δρομολόγιο γίνεται CANCELLED, ο Observer ειδοποιεί τους επιβάτες, οι πελάτες παίρνουν
 * επιστροφή 100% και τα πρακτορεία πίστωση στο wallet τους.</p>
 */
public final class TripCancellationService {

    private final DAOFactory daos;
    private final Supplier<String> session;
    private final WeatherDisruptionService disruptions;
    private final AgencyRequestService agencyRequests;

    public TripCancellationService(DAOFactory daos, Supplier<String> session,
            WeatherDisruptionService disruptions, AgencyRequestService agencyRequests) {
        this.daos = Objects.requireNonNull(daos, "daos");
        this.session = Objects.requireNonNull(session, "session");
        this.disruptions = Objects.requireNonNull(disruptions, "disruptions");
        this.agencyRequests = Objects.requireNonNull(agencyRequests, "agencyRequests");
    }

    /**
     * @return μήνυμα για τον διαχειριστή, με το πλήθος των επιστροφών που έμειναν σε εκκρεμότητα
     * @throws IllegalStateException αν δεν είναι συνδεδεμένος διαχειριστής ή αν το δρομολόγιο έχει ήδη
     *                               αναχωρήσει, ολοκληρωθεί ή ακυρωθεί
     */
    public String cancel(String tripCode, String reason) {
        requireAdmin();
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Συμπλήρωσε την αιτιολογία της ακύρωσης.");
        }
        Trip trip = daos.getTripDAO().findById(tripCode)
                .orElseThrow(() -> new IllegalArgumentException("Το δρομολόγιο δεν βρέθηκε."));
        switch (trip.getStatus()) {
            case DEPARTED, COMPLETED, CANCELLED -> throw new IllegalStateException(
                    "Ακύρωση γίνεται μόνο πριν την αναχώρηση και μόνο μία φορά.");
            default -> { }
        }
        List<String> pending = disruptions.cancelTrip(trip, reason.strip());
        agencyRequests.tripCancelled(trip);
        return "Το δρομολόγιο " + tripCode + " ακυρώθηκε."
                + (pending.isEmpty() ? "" : " Επιστροφές σε εκκρεμότητα: " + pending.size() + ".");
    }

    private void requireAdmin() {
        String user = session.get();
        if (user == null || !(daos.getUserDAO().findById(user).orElse(null) instanceof Admin)) {
            throw new IllegalStateException("Απαιτείται σύνδεση διαχειριστή.");
        }
    }
}
