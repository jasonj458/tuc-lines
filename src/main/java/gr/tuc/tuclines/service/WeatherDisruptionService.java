package gr.tuc.tuclines.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.policy.WeatherDecision;
import gr.tuc.tuclines.policy.WeatherPolicy;

/**
 * Εφαρμόζει τα δελτία καιρού στα δρομολόγια (L9, UC-30).
 *
 * <p>Για κάθε δρομολόγιο που φεύγει από το λιμάνι του δελτίου ρωτά την {@link WeatherPolicy}
 * (Strategy) και εκτελεί την απόφαση μόνο με τις μεταβάσεις του {@link Trip}. Οι ειδοποιήσεις
 * αλλαγής κατάστασης φεύγουν μόνες τους από τον {@link TripNotifier} (Observer).</p>
 */
public class WeatherDisruptionService {

    private final TripDAO trips;
    private final WeatherPolicy policy;
    private final TripNotifier notifier;
    private final BookingLifecycleService bookings;
    private final SystemConfig config;

    public WeatherDisruptionService(TripDAO trips, WeatherPolicy policy, TripNotifier notifier,
            BookingLifecycleService bookings, SystemConfig config) {
        this.trips = Objects.requireNonNull(trips, "trips");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.notifier = Objects.requireNonNull(notifier, "notifier");
        this.bookings = Objects.requireNonNull(bookings, "bookings");
        this.config = Objects.requireNonNull(config, "config");
    }

    /** Εφαρμόζει με τη σειρά τα δελτία ενός βήματος της προσομοίωσης. */
    public Map<String, WeatherDecision.Action> applyBulletins(List<WeatherBulletin> bulletins) {
        Map<String, WeatherDecision.Action> decisions = new LinkedHashMap<>();
        for (WeatherBulletin bulletin : bulletins) {
            decisions.putAll(applyBulletin(bulletin));
        }
        return decisions;
    }

    /**
     * Εφαρμόζει ένα δελτίο στα δρομολόγια του λιμανιού του.
     *
     * @return κωδικός δρομολογίου → ενέργεια, μόνο για όσα επηρεάστηκαν
     */
    public synchronized Map<String, WeatherDecision.Action> applyBulletin(WeatherBulletin bulletin) {
        Map<String, WeatherDecision.Action> decisions = new LinkedHashMap<>();
        for (Trip trip : trips.findAll()) {
            if (!trip.getRoute().getDeparturePort().getPortCode().equals(bulletin.getPortCode())) {
                continue;
            }
            WeatherDecision decision = policy.decide(trip, bulletin);
            if (decision.action() == WeatherDecision.Action.NONE) {
                continue;
            }
            apply(trip, decision);
            bulletin.addAffectedTrip(trip);
            decisions.put(trip.getTripCode(), decision.action());
        }
        return decisions;
    }

    private void apply(Trip trip, WeatherDecision decision) {
        switch (decision.action()) {
            case WARN:
                notifier.notifyPassengers(trip, decision.reason());
                break;
            case DELAY:
                boolean alreadyDelayed = trip.getStatus() == TripStatus.DELAYED;
                trip.delay(decision.newDeparture());
                if (alreadyDelayed) {
                    // Νέα ώρα χωρίς αλλαγή κατάστασης: ο Observer δεν ειδοποιεί, οπότε ειδοποιούμε εδώ.
                    notifier.notifyPassengers(trip, TripNotifier.messageFor(trip, TripStatus.DELAYED, TripStatus.DELAYED));
                }
                break;
            case RESTORE:
                trip.restoreSchedule(config);
                break;
            case CANCEL:
                trip.cancel(decision.reason());
                bookings.refundCancelledTrip(trip);     // BR-20: πλήρης επιστροφή σε όλες τις κρατήσεις
                break;
            default:
                break;
        }
    }
}
