package gr.tuc.tuclines.dao.json;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Optional;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.AgencyRequestDAO;
import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.interfaces.NotificationDAO;
import gr.tuc.tuclines.interfaces.PendingServiceCallDAO;
import gr.tuc.tuclines.interfaces.PortDAO;
import gr.tuc.tuclines.interfaces.RouteDAO;
import gr.tuc.tuclines.interfaces.ShipDAO;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.service.SalesEventReporter;
import gr.tuc.tuclines.service.WeatherDisruptionService;
import gr.tuc.tuclines.simulation.SimulationRunner;

/**
 * {@link DAOFactory} που αποθηκεύει σε αρχεία JSON μέσα σε έναν φάκελο (μοτίβα DAO, Abstract Factory).
 *
 * <p>Σε JSON γράφονται τα μόνιμα δεδομένα της εταιρείας, όσα φέρνει η εισαγωγή του παλιού
 * προγράμματος και αλλάζει ο διαχειριστής: {@code ports.json}, {@code ships.json},
 * {@code routes.json}, {@code users.json}, {@code agencies.json}.</p>
 *
 * <p>Οι κρατήσεις, τα δρομολόγια, τα αιτήματα πρακτορείων και οι ειδοποιήσεις διατηρούνται σε
 * {@code bookings.json}, {@code trips.json}, {@code agency-requests.json} και {@code notifications.json}.
 * Οι εκκρεμείς κλήσεις διατηρούνται στο {@code pending-calls.json}.</p>
 *
 * <p>Τα DAO δημιουργούνται με τη σειρά των σχέσεων: πρώτα λιμάνια και πλοία, μετά οι γραμμές
 * και οι χρήστες που δείχνουν σε αυτά.</p>
 */
public final class JsonDAOFactory extends DAOFactory {

    private final PortDAO portDAO;
    private final ShipDAO shipDAO;
    private final RouteDAO routeDAO;
    private final UserDAO userDAO;
    private final AgencyDAO agencyDAO;
    private final TripDAO tripDAO;
    private final BookingDAO bookingDAO;
    private final AgencyRequestDAO agencyRequestDAO;
    private final NotificationDAO notificationDAO;
    private final PendingServiceCallDAO pendingServiceCallDAO;
    private final JsonSnapshots<ClockSnapshot> clock;
    private final JsonSnapshots<SalesEventReporter.State> sales;
    private final JsonSnapshots<WeatherDisruptionService.State> weatherState;
    private final JsonSnapshots<SystemConfigSnapshot> configFile;

    /**
     * @param folder ο φάκελος των αρχείων· δημιουργείται αν δεν υπάρχει
     * @throws IllegalStateException αν κάποιο υπάρχον αρχείο είναι άκυρο
     */
    public JsonDAOFactory(Path folder) {
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            throw new UncheckedIOException("Δεν δημιουργείται ο φάκελος " + folder, e);
        }
        portDAO = new JsonPortDAO(folder.resolve("ports.json"));
        shipDAO = new JsonShipDAO(folder.resolve("ships.json"));
        routeDAO = new JsonRouteDAO(folder.resolve("routes.json"), portDAO, shipDAO);
        userDAO = new JsonUserDAO(folder.resolve("users.json"), portDAO);
        agencyDAO = new JsonAgencyDAO(folder.resolve("agencies.json"));
        tripDAO = new JsonTripDAO(folder.resolve("trips.json"), routeDAO, shipDAO);
        bookingDAO = new JsonBookingDAO(folder.resolve("bookings.json"), tripDAO, userDAO, agencyDAO);
        agencyRequestDAO = new JsonAgencyRequestDAO(folder.resolve("agency-requests.json"), agencyDAO, bookingDAO);
        notificationDAO = new JsonNotificationDAO(folder.resolve("notifications.json"), userDAO, agencyDAO, tripDAO);
        pendingServiceCallDAO = new JsonPendingServiceCallDAO(folder.resolve("pending-calls.json"));
        clock = new JsonSnapshots<>(folder.resolve("clock.json"), ClockSnapshot.class, ignored -> "simulation");
        sales = new JsonSnapshots<>(folder.resolve("sales-outbox.json"),
                SalesEventReporter.State.class, ignored -> "sales");
        weatherState = new JsonSnapshots<>(folder.resolve("weather-state.json"),
                WeatherDisruptionService.State.class, ignored -> "weather");
        configFile = new JsonSnapshots<>(folder.resolve("config.json"),
                SystemConfigSnapshot.class, ignored -> "config");
    }

    public Optional<WeatherDisruptionService.State> weatherState() {
        return weatherState.findById("weather");
    }

    public void saveWeatherState(WeatherDisruptionService.State state) {
        if (state == null) {
            weatherState.delete("weather");
        } else {
            weatherState.save("weather", state);
        }
    }

    public Optional<SystemConfig> systemConfig() {
        return configFile.findById("config").map(snap -> {
            var cfg = new SystemConfig(snap.reservationHoldMinutes(), snap.checkInOpenHoursBefore(),
                    snap.checkInCloseMinutesBefore());
            cfg.setPassengerSalesCloseMinutes(snap.passengerSalesCloseMinutes());
            cfg.setVehicleSalesCloseMinutes(snap.vehicleSalesCloseMinutes());
            cfg.setFreeCancelDelayMinutes(snap.freeCancelDelayMinutes());
            int weatherHours = snap.weatherCancelDelayHours();
            cfg.setWeatherCancelDelayHours(weatherHours <= 0 ? 3 : weatherHours);
            return cfg;
        });
    }

    public void saveSystemConfig(SystemConfig config) {
        if (config == null) {
            configFile.delete("config");
        } else {
            configFile.save("config", new SystemConfigSnapshot(config.getReservationHoldMinutes(),
                    config.getCheckInOpenHoursBefore(), config.getCheckInCloseMinutesBefore(),
                    config.getPassengerSalesCloseMinutes(), config.getVehicleSalesCloseMinutes(),
                    config.getFreeCancelDelayMinutes(), config.getWeatherCancelDelayHours()));
        }
    }

    private record SystemConfigSnapshot(int reservationHoldMinutes, int checkInOpenHoursBefore,
            int checkInCloseMinutesBefore, int passengerSalesCloseMinutes,
            int vehicleSalesCloseMinutes, int freeCancelDelayMinutes, int weatherCancelDelayHours) { }

    public Optional<SalesEventReporter.State> salesState() {
        return sales.findById("sales");
    }

    public void saveSalesState(SalesEventReporter.State state) {
        sales.save("sales", state);
    }

    public Optional<LocalDateTime> simulationTime() {
        return clock.findById("simulation").map(ClockSnapshot::time);
    }

    public Optional<SimulationRunner.Checkpoint> simulationCheckpoint() {
        return clock.findById("simulation").map(ClockSnapshot::session);
    }

    public void saveSimulationCheckpoint(SimulationRunner.Checkpoint session) {
        if (session == null) {
            clock.delete("simulation");
        } else {
            clock.save("simulation", new ClockSnapshot(session.time(), session));
        }
    }

    private record ClockSnapshot(LocalDateTime time, SimulationRunner.Checkpoint session) { }

    @Override
    public PortDAO getPortDAO() {
        return portDAO;
    }

    @Override
    public ShipDAO getShipDAO() {
        return shipDAO;
    }

    @Override
    public RouteDAO getRouteDAO() {
        return routeDAO;
    }

    @Override
    public UserDAO getUserDAO() {
        return userDAO;
    }

    @Override
    public AgencyDAO getAgencyDAO() {
        return agencyDAO;
    }

    @Override
    public TripDAO getTripDAO() {
        return tripDAO;
    }

    @Override
    public BookingDAO getBookingDAO() {
        return bookingDAO;
    }

    @Override
    public AgencyRequestDAO getAgencyRequestDAO() {
        return agencyRequestDAO;
    }

    @Override
    public NotificationDAO getNotificationDAO() {
        return notificationDAO;
    }

    @Override
    public PendingServiceCallDAO getPendingServiceCallDAO() {
        return pendingServiceCallDAO;
    }
}
