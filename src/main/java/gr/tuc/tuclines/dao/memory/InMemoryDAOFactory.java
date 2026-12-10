package gr.tuc.tuclines.dao.memory;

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
 * In-memory {@link DAOFactory} για tests και για να δουλέψουν οι υπηρεσίες πριν το D2.
 *
 * <p>Κάθε getter επιστρέφει το ίδιο DAO σε κάθε κλήση, ώστε όλοι οι καλώντες να
 * βλέπουν την ίδια αποθήκη.</p>
 */
public final class InMemoryDAOFactory extends DAOFactory {

    private final PortDAO portDAO = new InMemoryPortDAO();
    private final ShipDAO shipDAO = new InMemoryShipDAO();
    private final RouteDAO routeDAO = new InMemoryRouteDAO();
    private final TripDAO tripDAO = new InMemoryTripDAO();
    private final BookingDAO bookingDAO = new InMemoryBookingDAO();
    private final UserDAO userDAO = new InMemoryUserDAO();
    private final AgencyDAO agencyDAO = new InMemoryAgencyDAO();
    private final AgencyRequestDAO agencyRequestDAO = new InMemoryAgencyRequestDAO();
    private final NotificationDAO notificationDAO = new InMemoryNotificationDAO();
    private final PendingServiceCallDAO pendingServiceCallDAO = new InMemoryPendingServiceCallDAO();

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
    public TripDAO getTripDAO() {
        return tripDAO;
    }

    @Override
    public BookingDAO getBookingDAO() {
        return bookingDAO;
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
