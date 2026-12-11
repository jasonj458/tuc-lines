package gr.tuc.tuclines.interfaces;

/**
 * Abstract Factory που δίνει ένα DAO ανά οντότητα.
 *
 * <p>Οι υπηρεσίες ζητούν DAO από αυτή την κλάση και δεν ξέρουν αν η αποθήκευση
 * γίνεται στη μνήμη ({@code dao.memory}) ή σε αρχεία JSON ({@code dao.json}).
 * Νέα τεχνολογία αποθήκευσης σημαίνει νέο subclass, χωρίς αλλαγή στα services.</p>
 */
public abstract class DAOFactory {

    /** DAO για λιμάνια. */
    public abstract PortDAO getPortDAO();

    /** DAO για πλοία. */
    public abstract ShipDAO getShipDAO();

    /** DAO για γραμμές. */
    public abstract RouteDAO getRouteDAO();

    /** DAO για δρομολόγια. */
    public abstract TripDAO getTripDAO();

    /** DAO για κρατήσεις. */
    public abstract BookingDAO getBookingDAO();

    /** DAO για χρήστες κάθε ρόλου. */
    public abstract UserDAO getUserDAO();

    /** DAO για πρακτορεία. */
    public abstract AgencyDAO getAgencyDAO();

    /** DAO για αιτήματα πρακτορείων. */
    public abstract AgencyRequestDAO getAgencyRequestDAO();

    /** DAO για ειδοποιήσεις. */
    public abstract NotificationDAO getNotificationDAO();

    /** DAO για εκκρεμείς κλήσεις εξωτερικών υπηρεσιών. */
    public abstract PendingServiceCallDAO getPendingServiceCallDAO();
}
