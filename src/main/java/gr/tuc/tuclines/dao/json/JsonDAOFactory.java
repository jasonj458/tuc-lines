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

/**
 * {@link DAOFactory} που αποθηκεύει σε αρχεία JSON μέσα σε έναν φάκελο (μοτίβα DAO, Abstract Factory).
 *
 * <p>Σε JSON γράφονται τα μόνιμα δεδομένα της εταιρείας, όσα φέρνει η εισαγωγή του παλιού
 * προγράμματος και αλλάζει ο διαχειριστής: {@code ports.json}, {@code ships.json},
 * {@code routes.json}, {@code users.json}, {@code agencies.json}.</p>
 *
 * <p>Οι κρατήσεις και τα δρομολόγια διατηρούνται στο {@code bookings.json} και στο {@code trips.json}.
 * Τα εισερχόμενα αιτήματα, οι ειδοποιήσεις και οι εκκρεμείς κλήσεις μιας εκτέλεσης μένουν στη μνήμη.</p>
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
    private final JsonSnapshots<ClockSnapshot> clock;
    private final InMemoryDAOFactory runtime = new InMemoryDAOFactory();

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
        clock = new JsonSnapshots<>(folder.resolve("clock.json"), ClockSnapshot.class, ignored -> "simulation");
    }

    public Optional<LocalDateTime> simulationTime() {
        return clock.findById("simulation").map(ClockSnapshot::time);
    }

    public void saveSimulationTime(LocalDateTime time) {
        if (time == null) {
            clock.delete("simulation");
        } else {
            clock.save("simulation", new ClockSnapshot(time));
        }
    }

    private record ClockSnapshot(LocalDateTime time) { }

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
        return runtime.getAgencyRequestDAO();
    }

    @Override
    public NotificationDAO getNotificationDAO() {
        return runtime.getNotificationDAO();
    }

    @Override
    public PendingServiceCallDAO getPendingServiceCallDAO() {
        return runtime.getPendingServiceCallDAO();
    }
}
