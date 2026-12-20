package gr.tuc.tuclines.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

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
 * <p>Για κάθε δρομολόγιο ρωτά την {@link WeatherPolicy}
 * (Strategy) και εκτελεί την απόφαση μόνο με τις μεταβάσεις του {@link Trip}. Οι ειδοποιήσεις
 * αλλαγής κατάστασης φεύγουν μόνες τους από τον {@link TripNotifier} (Observer).</p>
 */
public class WeatherDisruptionService {

    private final TripDAO trips;
    private final WeatherPolicy policy;
    private final TripNotifier notifier;
    private final BookingLifecycleService bookings;
    private final SystemConfig config;

    private final Map<String, WeatherBulletin> applied = new HashMap<>();   // ανά κωδικό δελτίου
    private final Set<String> supersededIds = new HashSet<>();              // παλιά δελτία που αναθεωρήθηκαν
    private final List<String> failedRefunds = new ArrayList<>();           // κρατήσεις για νέα προσπάθεια

    public WeatherDisruptionService(TripDAO trips, WeatherPolicy policy, TripNotifier notifier,
            BookingLifecycleService bookings, SystemConfig config) {
        this.trips = Objects.requireNonNull(trips, "trips");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.notifier = Objects.requireNonNull(notifier, "notifier");
        this.bookings = Objects.requireNonNull(bookings, "bookings");
        this.config = Objects.requireNonNull(config, "config");
    }

    /** Εφαρμόζει τα δελτία ενός βήματος της προσομοίωσης, από το παλαιότερο στο νεότερο (οι αναθεωρήσεις μετά το αρχικό). */
    public synchronized Map<String, WeatherDecision.Action> applyBulletins(List<WeatherBulletin> bulletins) {
        Objects.requireNonNull(bulletins, "bulletins");
        Map<String, WeatherDecision.Action> decisions = new LinkedHashMap<>();
        List<WeatherBulletin> byTime = new ArrayList<>(bulletins);
        byTime.sort(Comparator.comparing(WeatherBulletin::getIssuedAt));
        List<WeatherBulletin> inOrder = orderBySupersedes(byTime);
        for (WeatherBulletin bulletin : inOrder) {
            decisions.putAll(applyBulletin(bulletin));
        }
        return decisions;
    }

    private static List<WeatherBulletin> orderBySupersedes(List<WeatherBulletin> byTime) {
        Map<String, WeatherBulletin> byId = new LinkedHashMap<>();
        for (WeatherBulletin b : byTime) {
            byId.put(b.getBulletinId(), b);
        }
        List<WeatherBulletin> ordered = new ArrayList<>(byTime.size());
        Set<String> visited = new HashSet<>();
        Set<String> visiting = new HashSet<>();
        for (WeatherBulletin b : byTime) {
            visitBulletin(b, byId, visited, visiting, ordered);
        }
        return ordered;
    }

    private static void visitBulletin(WeatherBulletin bulletin, Map<String, WeatherBulletin> byId,
            Set<String> visited, Set<String> visiting, List<WeatherBulletin> ordered) {
        String id = bulletin.getBulletinId();
        if (visited.contains(id) || !visiting.add(id)) {
            return;
        }
        String prevId = bulletin.getSupersedes();
        if (prevId != null && byId.containsKey(prevId)) {
            visitBulletin(byId.get(prevId), byId, visited, visiting, ordered);
        }
        visiting.remove(id);
        visited.add(id);
        ordered.add(bulletin);
    }

    /**
     * Εφαρμόζει ένα δελτίο στα δρομολόγια που φεύγουν από το λιμάνι του ή φτάνουν σε αυτό.
     * Δελτίο που έχει ήδη εφαρμοστεί ή έχει ήδη αναθεωρηθεί (παλιό) αγνοείται.
     *
     * @return κωδικός δρομολογίου → ενέργεια, μόνο για όσα επηρεάστηκαν
     */
    public synchronized Map<String, WeatherDecision.Action> applyBulletin(WeatherBulletin bulletin) {
        Map<String, WeatherDecision.Action> decisions = new LinkedHashMap<>();
        String id = bulletin.getBulletinId();
        if (applied.containsKey(id) || supersededIds.contains(id)) {
            if (supersededIds.contains(id) && bulletin.getSupersedes() != null) {
                supersededIds.add(bulletin.getSupersedes());
            }
            return decisions;
        }
        String supersededId = bulletin.getSupersedes();
        WeatherBulletin superseded = supersededId == null ? null : applied.get(supersededId);
        List<WeatherBulletin> otherBans = applied.values().stream()
                .filter(WeatherBulletin::isSailingBan)
                .filter(ban -> !ban.getBulletinId().equals(supersededId))
                .filter(ban -> !supersededIds.contains(ban.getBulletinId()))
                .toList();
        for (Trip trip : trips.findAll()) {
            WeatherDecision decision = policy.decide(trip, bulletin, superseded, otherBans);
            if (decision.action() == WeatherDecision.Action.NONE) {
                continue;
            }
            trip.attach(notifier);      // και για δρομολόγια που μπήκαν μετά το watch (δεν διπλοεγγράφεται)
            apply(trip, decision);
            bulletin.addAffectedTrip(trip);
            decisions.put(trip.getTripCode(), decision.action());
        }
        applied.put(id, bulletin);
        if (bulletin.getSupersedes() != null) {
            supersededIds.add(bulletin.getSupersedes());
        }
        return decisions;
    }

    /** Νέα εκτέλεση προσομοίωσης: ξεχνά τα δελτία που εφαρμόστηκαν, ώστε να ξαναεφαρμοστούν. */
    public synchronized void reset() {
        applied.clear();
        supersededIds.clear();
        failedRefunds.clear();
    }

    /** Κρατήσεις ακυρωμένων δρομολογίων που δεν επιστράφηκαν· ξαναδοκιμάζονται με {@code refundCancelledTrip}. */
    public synchronized List<String> getFailedRefunds() {
        return List.copyOf(failedRefunds);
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
                failedRefunds.addAll(bookings.refundCancelledTrip(trip));   // BR-20: πλήρης επιστροφή σε όλες
                break;
            default:
                break;
        }
    }
}
