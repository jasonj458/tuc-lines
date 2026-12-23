package gr.tuc.tuclines.simulation;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.tuc.tuclines.integration.FetchWindow;
import gr.tuc.tuclines.interfaces.AgencyGateway;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.PendingServiceCallDAO;
import gr.tuc.tuclines.interfaces.ResultsReport;
import gr.tuc.tuclines.interfaces.ScenarioService;
import gr.tuc.tuclines.interfaces.ScenarioInfo;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.WeatherService;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.ExternalService;
import gr.tuc.tuclines.model.operations.PendingServiceCall;
import gr.tuc.tuclines.model.operations.ServiceCallStatus;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.policy.WeatherDecision;
import gr.tuc.tuclines.service.AgencyRequestService;
import gr.tuc.tuclines.service.BookingLifecycleService;
import gr.tuc.tuclines.service.SalesEventReporter;
import gr.tuc.tuclines.service.WeatherDisruptionService;
import gr.tuc.tuclines.service.TripReadiness;

/**
 * Η ωριαία προσομοίωση (S1). Σε κάθε {@link #step()} προχωρά το κοινό {@link SystemClock} κατά μία ώρα
 * και, με τη σειρά της Αναφοράς Φάσης ΙΙ §3.4:
 * <ol>
 *   <li>λήγει τις κρατήσεις που πέρασαν την προθεσμία δέσμευσης,</li>
 *   <li>φέρνει τα νέα δελτία καιρού και τα εφαρμόζει στα δρομολόγια (ακύρωση: επιστροφές και κρατήσεις πρακτορείων),</li>
 *   <li>φέρνει τα νέα αιτήματα πρακτορείων, τα εκτελεί και στέλνει ένα αποτέλεσμα ανά αίτημα,</li>
 *   <li>ανοίγει/κλείνει το check-in και κάνει αναχώρηση/άφιξη όταν έρθει η ώρα,</li>
 *   <li>ξαναδοκιμάζει εκκρεμείς επιστροφές ακυρωμένων δρομολογίων και δηλώνει πωλήσεις πελατών.</li>
 * </ol>
 * Όλα διαβάζουν το ίδιο ρολόι, άρα και η ένδειξη ώρας του GUI (SystemClock.now()) συμφωνεί.
 * Το {@link #reset()} επαναφέρει την επιχειρησιακή κατάσταση των δρομολογίων για επανάληψη σεναρίου·
 * κρατήσεις, wallet και πληρωμές μένουν ως καταγεγραμμένο ιστορικό.
 */
public class SimulationRunner {

    public record Checkpoint(String scenarioId, LocalDate anchor, LocalDateTime time,
            LocalDateTime lastWeatherFetch, LocalDateTime lastAgencyFetch,
            List<AgencyRequestResult> pendingResults, Map<String, Trip.OperationalState> initialTrips) {

        public Checkpoint {
            pendingResults = pendingResults == null ? List.of() : List.copyOf(pendingResults);
            initialTrips = initialTrips == null ? Map.of() : Map.copyOf(initialTrips);
        }

        public Checkpoint(String scenarioId, LocalDate anchor, LocalDateTime time,
                LocalDateTime lastWeatherFetch, LocalDateTime lastAgencyFetch) {
            this(scenarioId, anchor, time, lastWeatherFetch, lastAgencyFetch, List.of());
        }

        public Checkpoint(String scenarioId, LocalDate anchor, LocalDateTime time,
                LocalDateTime lastWeatherFetch, LocalDateTime lastAgencyFetch, List<AgencyRequestResult> pendingResults) {
            this(scenarioId, anchor, time, lastWeatherFetch, lastAgencyFetch, pendingResults, Map.of());
        }
    }

    private java.util.function.Consumer<Checkpoint> checkpoint = ignored -> { };
    private String scenarioId;
    private LocalDate anchor;
    private Map<String, Trip.OperationalState> initialTrips = Map.of();

    public synchronized void configureCheckpoint(Checkpoint restored,
            java.util.function.Consumer<Checkpoint> saveCheckpoint) {
        checkpoint = Objects.requireNonNull(saveCheckpoint);
        if (restored != null) {
            scenarioId = restored.scenarioId();
            anchor = restored.anchor();
            lastWeatherFetch = restored.lastWeatherFetch();
            lastAgencyFetch = restored.lastAgencyFetch();
            initialTrips = restored.initialTrips();
            outbox.clear();
            outbox.addAll(restored.pendingResults());
            clock.setTime(restored.time());
        }
        if (agencyRequests != null) {
            for (AgencyRequestResult pending : agencyRequests.pendingResults()) {
                if (outbox.stream().noneMatch(existing -> existing.requestId().equals(pending.requestId()))) {
                    outbox.add(pending);
                }
            }
        }
    }

    public synchronized Checkpoint currentCheckpoint() {
        return lastWeatherFetch == null ? null
                : new Checkpoint(scenarioId, anchor, clock.now(), lastWeatherFetch, lastAgencyFetch,
                        List.copyOf(outbox), initialTrips);
    }

    public List<ScenarioInfo> listScenarios() throws IntegrationException {
        return scenarios.listScenarios();
    }

    private final ScenarioService scenarios;
    private final WeatherService weatherService;
    private final WeatherDisruptionService weather;
    private final BookingLifecycleService bookings;
    private final TripDAO trips;
    private final SystemConfig config;
    private final SystemClock clock = SystemClock.getInstance();

    private final AgencyGateway agencyGateway;            // null: προσομοίωση χωρίς πρακτορεία
    private final AgencyRequestService agencyRequests;
    private SalesEventReporter salesReporter;                // προαιρετικός: δήλωση πωλήσεων εκτός πρακτορείων
    private PendingServiceCallDAO pendingCalls;

    private LocalDateTime lastWeatherFetch;      // τα δελτία φέρνονται στο (τελευταία φορά, τώρα]
    private LocalDateTime lastAgencyFetch;       // το ίδιο για τα αιτήματα πρακτορείων
    /** Αποτελέσματα που δεν στάλθηκαν ακόμη (π.χ. ο server δεν απάντησε)· ξαναστέλνονται στο επόμενο βήμα. */
    private final List<AgencyRequestResult> outbox = new ArrayList<>();

    public synchronized void configureOutbox(PendingServiceCallDAO pendingCalls) {
        this.pendingCalls = pendingCalls;
    }

    public SimulationRunner(ScenarioService scenarios, WeatherService weatherService,
            WeatherDisruptionService weather, BookingLifecycleService bookings, TripDAO trips,
            SystemConfig config) {
        this(scenarios, weatherService, weather, bookings, trips, config, null, null);
    }

    /** Πλήρης προσομοίωση: και τα αιτήματα των πρακτορείων από το mock service. */
    public SimulationRunner(ScenarioService scenarios, WeatherService weatherService,
            WeatherDisruptionService weather, BookingLifecycleService bookings, TripDAO trips,
            SystemConfig config, AgencyGateway agencyGateway, AgencyRequestService agencyRequests) {
        if ((agencyGateway == null) != (agencyRequests == null)) {
            throw new IllegalArgumentException("agencyGateway and agencyRequests go together");
        }
        this.agencyGateway = agencyGateway;
        this.agencyRequests = agencyRequests;
        this.scenarios = Objects.requireNonNull(scenarios, "scenarios");
        this.weatherService = Objects.requireNonNull(weatherService, "weatherService");
        this.weather = Objects.requireNonNull(weather, "weather");
        this.bookings = Objects.requireNonNull(bookings, "bookings");
        this.trips = Objects.requireNonNull(trips, "trips");
        this.config = Objects.requireNonNull(config, "config");
    }

    /**
     * Επιλέγει το σενάριο του mock service και βάζει το ρολόι στην ώρα έναρξής του.
     * Η ώρα έναρξης δίνεται από τον καλούντα, γιατί το συμβόλαιο ScenarioService δεν την επιστρέφει.
     */
    public synchronized void start(String scenarioId, LocalDate anchor, LocalDateTime startTime)
            throws IntegrationException {
        Objects.requireNonNull(startTime, "startTime");
        if (lastWeatherFetch != null && Objects.equals(this.scenarioId, scenarioId)
                && Objects.equals(this.anchor, anchor) && startTime.equals(clock.now())) {
            return;
        }
        scenarios.selectScenario(scenarioId, anchor);
        if (lastWeatherFetch != null) {
            restoreScenarioTrips();
        }
        var baseline = new java.util.LinkedHashMap<String, Trip.OperationalState>();
        for (Trip trip : trips.findAll()) {
            baseline.put(trip.getTripCode(), trip.operationalState());
        }
        initialTrips = Map.copyOf(baseline);
        this.scenarioId = scenarioId;
        this.anchor = anchor;
        weather.reset();                // τα δελτία μιας νέας εκτέλεσης δεν είναι «διπλά» της προηγούμενης
        resetAgencies();
        clock.setTime(startTime);
        lastWeatherFetch = startTime;
        lastAgencyFetch = startTime;
        checkpoint.accept(currentCheckpoint());
    }

    public synchronized void setAgencyPriority(boolean settlementsFirst) {
        if (agencyRequests != null) {
            agencyRequests.setPriorityPolicy(settlementsFirst
                    ? new gr.tuc.tuclines.policy.SettlementsFirstPolicy()
                    : new gr.tuc.tuclines.policy.ArrivalOrderPolicy());
        }
    }

    /** Ενεργοποιεί τη δήλωση των πωλήσεων και ακυρώσεων πελατών στο τέλος κάθε βήματος. */
    public synchronized void setSalesReporter(SalesEventReporter salesReporter) {
        this.salesReporter = salesReporter;
    }

    /** Τέλος εκτέλεσης: ο mock server ξεκινά από την αρχή και το ρολόι επιστρέφει στον πραγματικό χρόνο. */
    public synchronized void reset() throws IntegrationException {
        try {
            scenarios.resetRun();
            weather.reset();
            resetAgencies();
            restoreScenarioTrips();
            checkpoint.accept(null);
        } finally {
            clock.useRealTime();
            lastWeatherFetch = null;
            lastAgencyFetch = null;
            initialTrips = Map.of();
        }
    }

    private void restoreScenarioTrips() {
        for (Trip trip : trips.findAll()) {
            synchronized (trip) {
                Trip.OperationalState baseline = initialTrips.get(trip.getTripCode());
                if (baseline != null && !baseline.equals(trip.operationalState())) {
                    trip.restoreOperationalState(baseline);
                    trips.save(trip.getTripCode(), trip);
                } else if (initialTrips.isEmpty() && trip.getStatus() == TripStatus.DELAYED) {
                    trip.restoreSchedule(config);
                    trips.save(trip.getTripCode(), trip);
                }
            }
        }
    }

    /** Ένα ωριαίο βήμα. Επιστρέφει τα γεγονότα του βήματος (για το GUI και τα tests). */
    public synchronized List<String> step() {
        if (lastWeatherFetch == null) {
            throw new IllegalStateException("call start() before step()");
        }
        clock.advanceHours(1);
        LocalDateTime now = clock.now();
        List<String> events = new ArrayList<>();

        expireBookings(events);
        boolean weatherKnown = applyWeather(now, events);
        handleAgencyRequests(now, events);
        List<Trip> allTrips = trips.findAll();
        for (Trip trip : allTrips) {
            advanceTrip(trip, allTrips, now, weatherKnown, events);
            bookings.synchronizeVoyageBookings(trip);
        }
        for (String recovered : weather.retryFailedRefunds()) {
            events.add("Επαναληπτική επιστροφή ακυρωμένου δρομολογίου " + recovered);
        }
        if (agencyRequests != null) {
            for (Trip trip : allTrips) {
                if (trip.getStatus() == TripStatus.CANCELLED) {
                    agencyRequests.tripCancelled(trip)
                            .forEach(code -> events.add("Ακύρωση κράτησης πρακτορείου " + code + " λόγω καιρού"));
                }
            }
        }
        bookings.reconcileOutstandingCharges();
        if (salesReporter != null) {
            events.addAll(salesReporter.report());         // μετά τις λήξεις, ώστε να δηλωθούν κι αυτές
        }
        checkpoint.accept(currentCheckpoint());
        return events;
    }

    /** @return false αν τα δελτία δεν ελήφθησαν· τότε κανένα πλοίο δεν αναχωρεί σε αυτό το βήμα */
    private boolean applyWeather(LocalDateTime now, List<String> events) {
        try {
            FetchWindow window = FetchWindow.since(lastWeatherFetch, now);     // το πολύ 336 ώρες πίσω
            Map<String, WeatherDecision.Action> decisions =
                    weather.applyBulletins(weatherService.fetchBulletins(window.from(), window.to()));
            weather.setWeatherKnown(true);
            decisions.forEach((tripCode, action) -> {
                events.add("Καιρός: " + tripCode + " → " + action);
                if (action == WeatherDecision.Action.CANCEL && agencyRequests != null) {
                    trips.findById(tripCode).ifPresent(trip -> agencyRequests.tripCancelled(trip)
                            .forEach(code -> events.add("Ακύρωση κράτησης πρακτορείου " + code + " λόγω καιρού")));
                }
            });
            lastWeatherFetch = now;     // μόνο μετά την ολοκλήρωση και της ακύρωσης πρακτορείων
            return true;
        } catch (IntegrationException | RuntimeException failure) {
            weather.setWeatherKnown(false);
            events.add("Αποτυχία υπηρεσίας καιρού: " + failure.getMessage());
            return false;
        }
    }

    private void advanceTrip(Trip trip, List<Trip> allTrips, LocalDateTime now, boolean weatherKnown,
            List<String> events) {
        synchronized (trip) {
            TripStatus before = trip.getStatus();
            trip.refreshCheckIn(config);
            // Η κατάσταση του ίδιου πλοίου ελέγχεται και από τις χειροκίνητες αναχωρήσεις του λιμένα.
            synchronized (trip.getShip()) {
                // Χωρίς γνωστό καιρό δεν φεύγει πλοίο (BR-055): η αναχώρηση είναι μη αναστρέψιμη.
                if (trip.getStatus() == TripStatus.CHECK_IN_CLOSED && !now.isBefore(trip.getDepartureDateTime())) {
                    if (!weatherKnown) {
                        events.add("Δρομολόγιο " + trip.getTripCode() + ": αναχώρηση σε αναμονή (άγνωστος καιρός)");
                    } else if (weather.hasActiveSailingBan(trip)) {
                        events.add("Δρομολόγιο " + trip.getTripCode() + ": αναχώρηση σε αναμονή (απαγορευτικό απόπλου)");
                    } else if (TripReadiness.shipIsSailing(trip, allTrips)) {
                        events.add("Δρομολόγιο " + trip.getTripCode() + ": αναχώρηση σε αναμονή (το πλοίο εκτελεί άλλο δρομολόγιο)");
                    } else if (!TripReadiness.isReady(trip, allTrips, now)) {
                        events.add("Δρομολόγιο " + trip.getTripCode() + ": αναχώρηση σε αναμονή (προετοιμασία πλοίου)");
                    } else {
                        trip.depart();
                    }
                }
                if (trip.getStatus() == TripStatus.DEPARTED && !now.isBefore(trip.getArrivalDateTime())) {
                    trip.arrive();
                }
            }
            if (trip.getStatus() != before) {
                events.add("Δρομολόγιο " + trip.getTripCode() + ": " + before + " → " + trip.getStatus());
            }
        }
    }

    /**
     * Αιτήματα πρακτορείων του διαστήματος (τελευταία λήψη, τώρα]: εκτέλεση και αποστολή αποτελεσμάτων.
     * Αν αποτύχει η λήψη, το επόμενο βήμα ξαναζητά το ίδιο διάστημα. Αν αποτύχει η αποστολή, τα
     * αποτελέσματα μένουν στο outbox· ένα αίτημα δεν εκτελείται δεύτερη φορά (κανόνας 17).
     */
    private void handleAgencyRequests(LocalDateTime now, List<String> events) {
        if (agencyGateway == null) {
            return;
        }
        try {
            FetchWindow window = FetchWindow.since(lastAgencyFetch, now);
            List<AgencyRequestResult> results = agencyRequests.process(
                    agencyGateway.fetchRequests(window.from(), window.to()));
            lastAgencyFetch = now;
            for (AgencyRequestResult result : results) {
                events.add("Αίτημα πρακτορείου " + result.requestId() + ": " + result.status()
                        + (result.reason() == null ? "" : " (" + result.reason() + ")"));
            }
            outbox.addAll(results);
        } catch (IntegrationException failure) {
            events.add("Αποτυχία λήψης αιτημάτων πρακτορείων: " + failure.getMessage());
        }
        if (outbox.isEmpty()) {
            return;
        }
        flushAgencyOutbox(events);
    }

    public synchronized boolean flushAgencyOutbox(List<String> events) {
        if (agencyGateway == null || outbox.isEmpty()) {
            return true;
        }
        try {
            List<AgencyRequestResult> batch = List.copyOf(outbox);
            List<String> sentIds = batch.stream().map(AgencyRequestResult::requestId).toList();
            ResultsReport report = agencyGateway.postResults(batch);
            List<String> unknown = report.unknownRequestIds();
            List<String> errors = report.errors();
            if (!unknown.isEmpty() || !errors.isEmpty()) {
                String diagnostic = "Άγνωστα αιτήματα: " + unknown + " · Σφάλματα: " + errors;
                events.add(diagnostic);
                if (pendingCalls != null) {
                    String id = "AGENCY-RESULTS-" + sentIds.get(0);
                    pendingCalls.save(id, new PendingServiceCall(id, ExternalService.AGENCY_SERVICE,
                            "POST_AGENCY_RESULTS", diagnostic, 0, clock.now(), ServiceCallStatus.ABANDONED));
                }
            }
            outbox.removeIf(result -> unknown.contains(result.requestId()));
            if (!unknown.isEmpty()) {
                agencyRequests.markResultsPosted(unknown);
            }
            if (report.isComplete(batch.size())) {
                agencyRequests.markResultsPosted(sentIds);
                outbox.clear();
                markAgencyOutboxCall(ServiceCallStatus.SUCCEEDED, sentIds);
                return true;
            }
            int permanent = unknown.size() + errors.size();
            if (permanent > 0 && report.stored() + permanent >= batch.size()) {
                List<String> remaining = outbox.stream().map(AgencyRequestResult::requestId).toList();
                agencyRequests.markResultsPosted(remaining);
                outbox.clear();
                markAgencyOutboxCall(ServiceCallStatus.ABANDONED, sentIds);
                events.add("Τα μόνιμα σφάλματα καταγράφηκαν χωρίς αυτόματη επανυποβολή.");
                return false;
            }
            events.add("Μερική αποδοχή αποτελεσμάτων πρακτορείων (" + report.stored() + "/" + batch.size() + ")");
            return false;
        } catch (IntegrationException failure) {
            events.add("Αποτυχία αποστολής αποτελεσμάτων (" + outbox.size() + "): " + failure.getMessage());
            markAgencyOutboxCall(ServiceCallStatus.PENDING, outbox.stream().map(AgencyRequestResult::requestId).toList());
            return false;
        }
    }

    private void markAgencyOutboxCall(ServiceCallStatus status, List<String> requestIds) {
        if (pendingCalls == null) {
            return;
        }
        String callId = "AGENCY-OUTBOX";
        PendingServiceCall existing = pendingCalls.findById(callId).orElse(null);
        if (status == ServiceCallStatus.SUCCEEDED && existing == null) {
            return;
        }
        int retries = existing == null ? 0 : existing.getRetryCount() + 1;
        pendingCalls.save(callId, new PendingServiceCall(callId, ExternalService.AGENCY_SERVICE,
                "POST_AGENCY_RESULTS", String.join(",", requestIds), retries, clock.now(), status));
    }

    /** Στην αρχή και στο τέλος κάθε εκτέλεσης: πρακτορεία και δηλώσεις πωλήσεων ξεκινούν από την αρχή. */
    private void resetAgencies() {
        if (agencyRequests != null) {
            agencyRequests.reset();
        }
        outbox.clear();
        if (salesReporter != null) {
            salesReporter.reset();
        }
    }

    private void expireBookings(List<String> events) {
        try {
            for (String code : bookings.expireOverdueBookings()) {
                events.add("Έληξε η κράτηση " + code);
            }
        } catch (BookingException failure) {
            events.add("Αποτυχία λήξης κρατήσεων: " + failure.getMessage());
        }
    }
}
