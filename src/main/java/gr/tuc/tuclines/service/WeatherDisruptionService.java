package gr.tuc.tuclines.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import gr.tuc.tuclines.interfaces.PendingServiceCallDAO;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.ExternalService;
import gr.tuc.tuclines.model.operations.PendingServiceCall;
import gr.tuc.tuclines.model.operations.ServiceCallStatus;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.model.operations.WeatherBulletinKind;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.policy.WeatherDecision;
import gr.tuc.tuclines.policy.WeatherPolicy;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Εφαρμόζει τα δελτία καιρού στα δρομολόγια (L9, UC-30).
 *
 * <p>Για κάθε δρομολόγιο ρωτά την {@link WeatherPolicy}
 * (Strategy) και εκτελεί την απόφαση μόνο με τις μεταβάσεις του {@link Trip}. Οι ειδοποιήσεις
 * αλλαγής κατάστασης φεύγουν μόνες τους από τον {@link TripNotifier} (Observer).</p>
 */
public class WeatherDisruptionService {

    public record BulletinSnapshot(String bulletinId, String portCode, LocalDateTime issuedAt,
            WeatherBulletinKind kind, LocalDateTime validFrom, LocalDateTime validTo,
            Integer windBeaufort, String supersedes) { }

    public record State(List<BulletinSnapshot> applied, Map<String, String> supersedesById,
            Set<String> supersededIds, List<String> failedRefunds, boolean weatherKnown) {
        public State {
            applied = applied == null ? List.of() : List.copyOf(applied);
            supersedesById = supersedesById == null ? Map.of() : Map.copyOf(supersedesById);
            supersededIds = supersededIds == null ? Set.of() : Set.copyOf(supersededIds);
            failedRefunds = failedRefunds == null ? List.of() : List.copyOf(failedRefunds);
        }
    }

    private final TripDAO trips;
    private final WeatherPolicy policy;
    private final TripNotifier notifier;
    private final BookingLifecycleService bookings;
    private final SystemConfig config;

    private final Map<String, WeatherBulletin> applied = new HashMap<>();   // ανά κωδικό δελτίου
    private final Map<String, String> supersedesById = new HashMap<>();     // κωδικός → προηγούμενο δελτίο
    private final Set<String> supersededIds = new HashSet<>();              // παλιά δελτία που αναθεωρήθηκαν
    private final List<String> failedRefunds = new ArrayList<>();           // κρατήσεις για νέα προσπάθεια
    private volatile boolean weatherKnown = true;
    private volatile List<WeatherBulletin> activeBans = List.of();
    private Consumer<State> saveState = ignored -> { };
    private PendingServiceCallDAO pendingCalls;

    public WeatherDisruptionService(TripDAO trips, WeatherPolicy policy, TripNotifier notifier,
            BookingLifecycleService bookings, SystemConfig config) {
        this.trips = Objects.requireNonNull(trips, "trips");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.notifier = Objects.requireNonNull(notifier, "notifier");
        this.bookings = Objects.requireNonNull(bookings, "bookings");
        this.config = Objects.requireNonNull(config, "config");
    }

    public synchronized void configurePersistence(State restored, Consumer<State> saveState) {
        this.saveState = saveState == null ? ignored -> { } : saveState;
        if (restored != null) {
            applied.clear();
            for (BulletinSnapshot snap : restored.applied()) {
                applied.put(snap.bulletinId(), new WeatherBulletin(snap.bulletinId(), snap.portCode(),
                        snap.issuedAt(), snap.kind(), snap.validFrom(), snap.validTo(),
                        snap.windBeaufort(), snap.supersedes()));
            }
            supersedesById.clear();
            supersedesById.putAll(restored.supersedesById());
            supersededIds.clear();
            supersededIds.addAll(restored.supersededIds());
            failedRefunds.clear();
            for (String code : restored.failedRefunds()) {
                if (!failedRefunds.contains(code)) {
                    failedRefunds.add(code);
                }
            }
            this.weatherKnown = restored.weatherKnown();
            publishActiveBans();
        }
    }

    public synchronized void configureOutbox(PendingServiceCallDAO pendingCalls) {
        this.pendingCalls = pendingCalls;
    }

    public boolean isWeatherKnown() {
        return weatherKnown;
    }

    /**
     * Ενεργό απαγορευτικό απόπλου στην τρέχουσα ώρα αναχώρησης του δρομολογίου (BR-025).
     * Η λήξη του απαγορευτικού επιτρέπει τον απόπλου.
     */
    public boolean hasActiveSailingBan(Trip trip) {
        Objects.requireNonNull(trip, "trip");
        LocalDateTime now = SystemClock.getInstance().now();
        LocalDateTime departure = trip.getDepartureDateTime();
        LocalDateTime effectiveTime = departure.isAfter(now) ? departure : now;
        String port = trip.getRoute().getDeparturePort().getPortCode();
        return activeBans.stream().filter(ban -> port.equals(ban.getPortCode()))
                .anyMatch(ban -> !effectiveTime.isBefore(ban.getBanStart()) && effectiveTime.isBefore(ban.getBanEnd()));
    }

    private void publishActiveBans() {
        activeBans = applied.values().stream().filter(WeatherBulletin::isSailingBan)
                .filter(ban -> !supersededIds.contains(ban.getBulletinId())).toList();
    }

    public synchronized void setWeatherKnown(boolean weatherKnown) {
        if (this.weatherKnown != weatherKnown) {
            this.weatherKnown = weatherKnown;
            persistState();
        }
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
                    persistState();
                }
            }
            return decisions;
        }
        String supersededId = bulletin.getSupersedes();
        WeatherBulletin superseded = supersededId == null ? null : applied.get(supersededId);
        if (bulletin.isSailingBan()) {
            List<WeatherBulletin> pendingBans = new ArrayList<>(activeBans);
            pendingBans.add(bulletin);
            activeBans = List.copyOf(pendingBans);
        }
        try {
            evaluateBulletin(bulletin, superseded, decisions);
        } catch (RuntimeException failure) {
            publishActiveBans();
            throw failure;
        }
        applied.put(id, bulletin);
        if (supersededId != null) {
            supersedesById.put(id, supersededId);
            supersededIds.add(supersededId);
        }
        persistState();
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
        activeBans = List.of();
        weatherKnown = true;
        saveState.accept(null);
    }

    /** Κρατήσεις ακυρωμένων δρομολογίων που δεν επιστράφηκαν· ξαναδοκιμάζονται με {@code refundCancelledTrip}. */
    public synchronized List<String> getFailedRefunds() {
        return List.copyOf(failedRefunds);
    }

    /** Επαναλαμβάνει επιστροφές που δεν ολοκληρώθηκαν (αποτυχημένες ή διακοπείσες από σφάλμα) σε ακυρωμένα δρομολόγια (BR-20). */
    public synchronized List<String> retryFailedRefunds() {
        List<String> newlyFailed = reconcileCancelledTrips();
        if (failedRefunds.isEmpty() && newlyFailed.isEmpty()) {
            return List.of();
        }
        List<String> recovered = new ArrayList<>();
        for (String bookingCode : List.copyOf(failedRefunds)) {
            if (bookings.retryCancelledBookingRefund(bookingCode)) {
                failedRefunds.remove(bookingCode);
                recovered.add(bookingCode);
                markPendingRefundResolved(bookingCode);
            }
        }
        if (!recovered.isEmpty() || !newlyFailed.isEmpty()) {
            persistState();
        }
        return recovered;
    }

    /**
     * Σαρώνοντας ήδη ακυρωμένα δρομολόγια, διασφαλίζει ότι καμία επιβεβαιωμένη κράτηση
     * δεν έμεινε χωρίς επιστροφή μετά από διακοπή ανάμεσα στην ακύρωση και την καταγραφή.
     */
    public synchronized List<String> reconcileCancelledTrips() {
        List<String> recorded = new ArrayList<>();
        for (Trip trip : trips.findAll()) {
            if (trip.getStatus() == TripStatus.CANCELLED) {
                for (String code : bookings.refundCancelledTrip(trip)) {
                    if (!failedRefunds.contains(code)) {
                        recorded.add(code);
                    }
                    recordFailedRefund(code);
                }
            }
        }
        return recorded;
    }

    private void persistState() {
        publishActiveBans();
        List<BulletinSnapshot> snaps = new ArrayList<>(applied.size());
        for (WeatherBulletin b : applied.values()) {
            snaps.add(new BulletinSnapshot(b.getBulletinId(), b.getPortCode(), b.getIssuedAt(),
                    b.getKind(), b.getValidFrom(), b.getValidTo(), b.getWindBeaufort(), b.getSupersedes()));
        }
        saveState.accept(new State(snaps, supersedesById, supersededIds, failedRefunds, weatherKnown));
    }

    private void recordFailedRefund(String bookingCode) {
        if (!failedRefunds.contains(bookingCode)) {
            failedRefunds.add(bookingCode);
        }
        if (pendingCalls != null) {
            String callId = "WEATHER-REFUND-" + bookingCode;
            PendingServiceCall existing = pendingCalls.findById(callId).orElse(null);
            int retries = existing == null ? 0 : existing.getRetryCount() + 1;
            pendingCalls.save(callId, new PendingServiceCall(callId, ExternalService.PAYMENT_GATEWAY,
                    "CANCELLED_TRIP_REFUND", bookingCode, retries, SystemClock.getInstance().now(),
                    ServiceCallStatus.PENDING));
        }
    }

    private void markPendingRefundResolved(String bookingCode) {
        if (pendingCalls != null) {
            String callId = "WEATHER-REFUND-" + bookingCode;
            pendingCalls.findById(callId).ifPresent(call -> {
                call.setStatus(ServiceCallStatus.SUCCEEDED);
                call.setLastAttemptAt(SystemClock.getInstance().now());
                pendingCalls.save(callId, call);
            });
        }
    }

    /**
     * Ακύρωση με απόφαση του διαχειριστή (FR-54). Ίδια βήματα με την ακύρωση λόγω καιρού, ώστε οι
     * ειδοποιήσεις και οι αποτυχημένες επιστροφές να ακολουθούν τον ίδιο δρόμο.
     *
     * @return οι κρατήσεις που η επιστροφή τους έμεινε σε εκκρεμότητα
     */
    public synchronized List<String> cancelTrip(Trip trip, String reason) {
        trip.attach(notifier);
        List<String> pending = cancelAndRefund(trip, reason);
        persistState();
        return pending;
    }

    private List<String> cancelAndRefund(Trip trip, String reason) {
        trip.cancel(reason);
        List<String> pending = bookings.refundCancelledTrip(trip);
        pending.forEach(this::recordFailedRefund);
        return pending;
    }

    private void apply(Trip trip, WeatherDecision decision) {
        switch (decision.action()) {
            case WARN:
                notifier.notifyPassengers(trip, decision.reason());
                break;
            case DELAY:
                boolean alreadyDelayed = trip.getStatus() == TripStatus.DELAYED;
                trip.delay(decision.newDeparture(),
                        java.time.Duration.ofHours(config.getWeatherCancelDelayHours()));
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
                cancelAndRefund(trip, decision.reason());
                break;
            default:
                break;
        }
    }
}
