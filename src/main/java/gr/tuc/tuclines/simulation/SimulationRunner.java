package gr.tuc.tuclines.simulation;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.ScenarioService;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.WeatherService;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.policy.WeatherDecision;
import gr.tuc.tuclines.service.BookingLifecycleService;
import gr.tuc.tuclines.service.WeatherDisruptionService;

/**
 * Η ωριαία προσομοίωση (S1). Σε κάθε {@link #step()} προχωρά το κοινό {@link SystemClock} κατά μία ώρα
 * και, με αυτή τη σειρά:
 * <ol>
 *   <li>φέρνει τα νέα δελτία καιρού και τα εφαρμόζει στα δρομολόγια,</li>
 *   <li>ανοίγει/κλείνει το check-in και κάνει αναχώρηση/άφιξη όταν έρθει η ώρα,</li>
 *   <li>λήγει τις κρατήσεις που πέρασαν τα 5 λεπτά.</li>
 * </ol>
 * Όλα διαβάζουν το ίδιο ρολόι, άρα και η ένδειξη ώρας του GUI (SystemClock.now()) συμφωνεί.
 */
public class SimulationRunner {

    private final ScenarioService scenarios;
    private final WeatherService weatherService;
    private final WeatherDisruptionService weather;
    private final BookingLifecycleService bookings;
    private final TripDAO trips;
    private final SystemConfig config;
    private final SystemClock clock = SystemClock.getInstance();

    private LocalDateTime lastWeatherFetch;      // τα δελτία φέρνονται στο (τελευταία φορά, τώρα]

    public SimulationRunner(ScenarioService scenarios, WeatherService weatherService,
            WeatherDisruptionService weather, BookingLifecycleService bookings, TripDAO trips,
            SystemConfig config) {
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
    public void start(String scenarioId, LocalDate anchor, LocalDateTime startTime) throws IntegrationException {
        scenarios.selectScenario(scenarioId, anchor);
        clock.setTime(Objects.requireNonNull(startTime, "startTime"));
        lastWeatherFetch = startTime;
    }

    /** Τέλος εκτέλεσης: ο mock server ξεκινά από την αρχή και το ρολόι επιστρέφει στον πραγματικό χρόνο. */
    public void reset() throws IntegrationException {
        scenarios.resetRun();
        clock.useRealTime();
        lastWeatherFetch = null;
    }

    /** Ένα ωριαίο βήμα. Επιστρέφει τα γεγονότα του βήματος (για το GUI και τα tests). */
    public synchronized List<String> step() {
        if (lastWeatherFetch == null) {
            throw new IllegalStateException("call start() before step()");
        }
        clock.advanceHours(1);
        LocalDateTime now = clock.now();
        List<String> events = new ArrayList<>();

        applyWeather(now, events);
        for (Trip trip : trips.findAll()) {
            advanceTrip(trip, now, events);
        }
        expireBookings(events);
        return events;
    }

    private void applyWeather(LocalDateTime now, List<String> events) {
        try {
            Map<String, WeatherDecision.Action> decisions =
                    weather.applyBulletins(weatherService.fetchBulletins(lastWeatherFetch, now));
            lastWeatherFetch = now;     // μόνο μετά από επιτυχία: αλλιώς το επόμενο βήμα ξαναζητά τα ίδια δελτία
            decisions.forEach((tripCode, action) -> events.add("Καιρός: " + tripCode + " → " + action));
        } catch (IntegrationException failure) {
            events.add("Αποτυχία υπηρεσίας καιρού: " + failure.getMessage());
        }
    }

    private void advanceTrip(Trip trip, LocalDateTime now, List<String> events) {
        TripStatus before = trip.getStatus();
        trip.refreshCheckIn(config);
        if (trip.getStatus() == TripStatus.CHECK_IN_CLOSED && !now.isBefore(trip.getDepartureDateTime())) {
            trip.depart();
        }
        if (trip.getStatus() == TripStatus.DEPARTED && !now.isBefore(trip.getArrivalDateTime())) {
            trip.arrive();
        }
        if (trip.getStatus() != before) {
            events.add("Δρομολόγιο " + trip.getTripCode() + ": " + before + " → " + trip.getStatus());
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
