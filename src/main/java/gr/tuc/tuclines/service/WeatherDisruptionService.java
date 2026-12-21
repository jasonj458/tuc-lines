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
    private final Map<String, String> supersedesById = new HashMap<>();     // κωδικός → προηγούμενο δελτίο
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
        if (visited.contains(id)) {
            return;
        }
        if (!visiting.add(id)) {
            throw new IllegalArgumentException("Κυκλική αναφορά supersedes στο δελτίο " + id);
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
        if (applied.containsKey(id)) {
            return decisions;
        }
        if (supersededIds.contains(id)) {
            String prevId = bulletin.getSupersedes();
            if (prevId != null) {
                if (createsCycle(id, prevId)) {
                    throw new IllegalArgumentException("Κυκλική αναφορά supersedes στο δελτίο " + id);
                }
                supersedesById.put(id, prevId);
                boolean newlyAdded = false;
                WeatherBulletin newlySupersededRoot = null;
                Set<String> seen = new HashSet<>();
                seen.add(id);
                String anc = prevId;
                while (anc != null && seen.add(anc)) {
                    if (supersededIds.add(anc)) {
                        newlyAdded = true;
                        WeatherBulletin candidate = applied.get(anc);
                        if (candidate != null) {
                            newlySupersededRoot = candidate;
                        }
                    }
                    anc = supersedesById.get(anc);
                }
                if (newlyAdded) {
                    for (WeatherBulletin desc : applied.values()) {
                        if (!supersededIds.contains(desc.getBulletinId()) && hasAncestor(desc.getBulletinId(), id)) {
                            evaluateBulletin(desc, newlySupersededRoot, decisions);
                        }
                    }
                }
            }
            return decisions;
        }
        String supersededId = bulletin.getSupersedes();
        WeatherBulletin superseded = supersededId == null ? null : applied.get(supersededId);
        evaluateBulletin(bulletin, superseded, decisions);
        applied.put(id, bulletin);
        if (supersededId != null) {
            supersedesById.put(id, supersededId);
            supersededIds.add(supersededId);
        }
        return decisions;
    }

    private void evaluateBulletin(WeatherBulletin bulletin, WeatherBulletin superseded,
            Map<String, WeatherDecision.Action> decisions) {
        String id = bulletin.getBulletinId();
        String supersededId = superseded == null ? bulletin.getSupersedes() : superseded.getBulletinId();
        List<WeatherBulletin> otherBans = applied.values().stream()
                .filter(WeatherBulletin::isSailingBan)
                .filter(ban -> !ban.getBulletinId().equals(id))
                .filter(ban -> supersededId == null || !ban.getBulletinId().equals(supersededId))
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
    }

    private boolean createsCycle(String id, String prevId) {
        Set<String> seen = new HashSet<>();
        String cur = prevId;
        while (cur != null && seen.add(cur)) {
            if (cur.equals(id)) {
                return true;
            }
            cur = supersedesById.get(cur);
        }
        return false;
    }

    private boolean hasAncestor(String startId, String targetId) {
        Set<String> seen = new HashSet<>();
        String cur = supersedesById.get(startId);
        while (cur != null && seen.add(cur)) {
            if (cur.equals(targetId)) {
                return true;
            }
            cur = supersedesById.get(cur);
        }
        return false;
    }

    /** Νέα εκτέλεση προσομοίωσης: ξεχνά τα δελτία που εφαρμόστηκαν, ώστε να ξαναεφαρμοστούν. */
    public synchronized void reset() {
        applied.clear();
        supersedesById.clear();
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
                    trips.save(trip.getTripCode(), trip);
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
