package gr.tuc.tuclines.service;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.booking.VehicleTicket;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.simulation.SystemClock;

/** Έλεγχος μεμονωμένων εισιτηρίων και καταγραφή κίνησης στο λιμάνι του υπαλλήλου. */
public final class PortOperationsService {
    private final DAOFactory daos;
    private final Supplier<String> currentUser;
    private final SystemConfig config;
    private final BooleanSupplier weatherKnown;
    private final Predicate<Trip> sailingBanActive;
    private final BiConsumer<Booking, List<Ticket>> onNoShow;

    public PortOperationsService(DAOFactory daos, Supplier<String> currentUser, SystemConfig config) {
        this(daos, currentUser, config, () -> true, trip -> false, (booking, noShows) -> { });
    }

    public PortOperationsService(DAOFactory daos, Supplier<String> currentUser, SystemConfig config,
            BooleanSupplier weatherKnown) {
        this(daos, currentUser, config, weatherKnown, trip -> false, (booking, noShows) -> { });
    }

    public PortOperationsService(DAOFactory daos, Supplier<String> currentUser, SystemConfig config,
            BooleanSupplier weatherKnown, BiConsumer<Booking, List<Ticket>> onNoShow) {
        this(daos, currentUser, config, weatherKnown, trip -> false, onNoShow);
    }

    public PortOperationsService(DAOFactory daos, Supplier<String> currentUser, SystemConfig config,
            BooleanSupplier weatherKnown, Predicate<Trip> sailingBanActive,
            BiConsumer<Booking, List<Ticket>> onNoShow) {
        this.daos = daos;
        this.currentUser = currentUser;
        this.config = config;
        this.weatherKnown = Objects.requireNonNull(weatherKnown, "weatherKnown");
        this.sailingBanActive = Objects.requireNonNull(sailingBanActive, "sailingBanActive");
        this.onNoShow = Objects.requireNonNull(onNoShow, "onNoShow");
    }

    /**
     * Check-in ενός εισιτηρίου (UC-12).
     *
     * @return οι ειδικές ανάγκες του επιβάτη, για να τις δει ο υπάλληλος, ή κενό κείμενο
     */
    public synchronized String checkIn(String bookingCode, String ticketNumber, String document, String proof) {
        Ticket checked = onOpenTicket(bookingCode, ticketNumber, ticket -> {
            if (ticket.getBooking().isPaymentUnresolved()) {
                throw new IllegalStateException("Εκκρεμεί έλεγχος πληρωμής για την κράτηση· δοκιμάστε ξανά.");
            }
            if (ticket.isCheckedIn()) {
                throw new IllegalStateException("Το εισιτήριο δεν είναι διαθέσιμο για νέο check-in.");
            }
            String doc = document == null ? "" : document.strip();
            String cleanProof = proof == null ? "" : proof.strip();
            if (ticket instanceof PassengerTicket passenger
                    && (!passenger.getIdDocument().equalsIgnoreCase(doc)
                            || (passenger.getDiscountDocumentNumber() != null
                                    && !passenger.getDiscountDocumentNumber().isBlank()
                                    && !passenger.getDiscountDocumentNumber().equalsIgnoreCase(cleanProof)))) {
                throw new IllegalArgumentException("Τα στοιχεία ταυτότητας ή έκπτωσης δεν συμφωνούν.");
            }
            if (ticket instanceof VehicleTicket vehicle
                    && (!vehicle.getLicensePlate().equalsIgnoreCase(doc)
                            || !vehicle.getDriver().isPresent())) {
                throw new IllegalArgumentException("Έλεγξε την πινακίδα και το check-in του οδηγού.");
            }
            ticket.checkIn();
        });
        return checked instanceof PassengerTicket passenger && passenger.getSpecialNeeds() != null
                ? passenger.getSpecialNeeds() : "";
    }

    /** FR-49: ο επιβάτης βγαίνει προσωρινά. Το check-in του μένει έγκυρο. */
    public synchronized void temporaryExit(String bookingCode, String ticketNumber) {
        onOpenTicket(bookingCode, ticketNumber, ticket -> {
            if (!(ticket instanceof PassengerTicket passenger) || !passenger.isPresent()) {
                throw new IllegalStateException("Έξοδος γίνεται μόνο για επιβάτη που έχει κάνει check-in και είναι μέσα.");
            }
            passenger.leaveTemporarily();
        });
    }

    /** FR-49: ο επιβάτης ξαναμπαίνει. Ελέγχεται ξανά η ταυτότητα, χωρίς δεύτερο check-in (BR-011). */
    public synchronized void reenter(String bookingCode, String ticketNumber, String document) {
        onOpenTicket(bookingCode, ticketNumber, ticket -> {
            if (!(ticket instanceof PassengerTicket passenger) || !passenger.isTemporarilyOut()) {
                throw new IllegalStateException("Ο επιβάτης δεν έχει δηλωθεί σε προσωρινή έξοδο.");
            }
            if (document == null || !passenger.getIdDocument().equalsIgnoreCase(document.strip())) {
                throw new IllegalArgumentException("Τα στοιχεία ταυτότητας δεν συμφωνούν.");
            }
            passenger.reenter();
        });
    }

    /**
     * Κοινοί έλεγχοι για κάθε ενέργεια σε εισιτήριο: σωστό λιμάνι, ανοικτό check-in, κράτηση που δεν
     * αλλάζει αυτή τη στιγμή και ενεργό εισιτήριο. Μετά εκτελεί την ενέργεια και αποθηκεύει την κράτηση.
     */
    private Ticket onOpenTicket(String bookingCode, String ticketNumber, Consumer<Ticket> action) {
        PortStaff staff = staff();
        var booking = daos.getBookingDAO().findById(bookingCode)
                .orElseThrow(() -> new IllegalArgumentException("Η κράτηση δεν βρέθηκε."));
        var trip = booking.getTrip();
        requirePort(staff, trip.getRoute().getDeparturePort().getPortCode());
        synchronized (trip) {
            trip.refreshCheckIn(config);
            var now = SystemClock.getInstance().now();
            boolean open = trip.getStatus() == TripStatus.CHECK_IN_OPEN
                    || (trip.getStatus() == TripStatus.DELAYED
                            && !now.isBefore(trip.getDepartureDateTime().minusHours(config.getCheckInOpenHoursBefore()))
                            && now.isBefore(trip.getDepartureDateTime().minusMinutes(config.getCheckInCloseMinutesBefore())));
            synchronized (booking) {
                if (booking.getStatus() != BookingStatus.CONFIRMED || !open) {
                    throw new IllegalStateException("Το check-in δεν είναι ανοικτό για την κράτηση.");
                }
                if (booking.isChangeInProgress()) {
                    throw new IllegalStateException("Η κράτηση αλλάζει αυτή τη στιγμή· δοκιμάστε ξανά.");
                }
                var ticket = booking.getTickets().stream().filter(t -> t.getTicketNumber().equals(ticketNumber))
                        .findFirst().orElseThrow(() -> new IllegalArgumentException("Το εισιτήριο δεν βρέθηκε."));
                if (ticket.getStatus() != TicketStatus.ACTIVE) {
                    throw new IllegalStateException("Το εισιτήριο δεν είναι ενεργό.");
                }
                action.accept(ticket);
                daos.getBookingDAO().save(bookingCode, booking);
                return ticket;
            }
        }
    }

    public void depart(String tripCode) {
        PortStaff staff = staff();
        Trip trip = trip(tripCode);
        requirePort(staff, trip.getRoute().getDeparturePort().getPortCode());
        synchronized (trip) {
            var now = SystemClock.getInstance().now();
            trip.refreshCheckIn(config);
            requireClosedCheckIn(trip);
            if (now.isBefore(trip.getDepartureDateTime())) {
                throw new IllegalStateException("Η ώρα αναχώρησης δεν έχει φτάσει.");
            }
            requireNoSailingBan(trip);
            if (!weatherKnown.getAsBoolean()) {
                throw new IllegalStateException("Η αναχώρηση δεν επιτρέπεται χωρίς επιβεβαιωμένο δελτίο καιρού.");
            }
            synchronized (trip.getShip()) {
                var allTrips = daos.getTripDAO().findAll();
                requireShipInPort(trip, allTrips);
                if (!TripReadiness.isReady(trip, allTrips, now)) {
                    throw new IllegalStateException("Το πλοίο βρίσκεται ακόμη σε χρόνο προετοιμασίας.");
                }
                recordDeparture(tripCode, trip);
            }
        }
        VoyageBookings.update(daos.getBookingDAO(), trip, onNoShow);
    }

    /**
     * UC-19 / FR-51: έγκριση υπεύθυνου όταν λείπει έγκυρο δελτίο καιρού ή δεν έχει συμπληρωθεί
     * ο χρόνος προετοιμασίας. Το check-in πρέπει να έχει κλείσει και δεν παρακάμπτεται απαγορευτικό.
     */
    public void approveDeparture(String tripCode) {
        String user = currentUser.get();
        if (user == null || !(daos.getUserDAO().findById(user).orElse(null) instanceof Admin)) {
            throw new IllegalStateException("Η έγκριση αναχώρησης απαιτεί διαχειριστή.");
        }
        Trip trip = trip(tripCode);
        synchronized (trip) {
            var now = SystemClock.getInstance().now();
            trip.refreshCheckIn(config);
            requireClosedCheckIn(trip);
            if (now.isBefore(trip.getDepartureDateTime())) {
                throw new IllegalStateException("Η ώρα αναχώρησης δεν έχει φτάσει.");
            }
            requireNoSailingBan(trip);
            synchronized (trip.getShip()) {
                var allTrips = daos.getTripDAO().findAll();
                requireShipInPort(trip, allTrips);
                boolean weatherOk = weatherKnown.getAsBoolean();
                boolean shipReady = TripReadiness.isReady(trip, allTrips, now);
                if (weatherOk && shipReady) {
                    throw new IllegalStateException(
                            "Η έγκριση χρειάζεται μόνο όταν λείπει έγκυρο δελτίο καιρού ή εκκρεμεί προετοιμασία πλοίου.");
                }
                recordDeparture(tripCode, trip);
            }
        }
        VoyageBookings.update(daos.getBookingDAO(), trip, onNoShow);
    }

    private static void requireShipInPort(Trip trip, List<Trip> allTrips) {
        if (TripReadiness.shipIsSailing(trip, allTrips)) {
            throw new IllegalStateException("Το πλοίο εκτελεί ήδη άλλο δρομολόγιο.");
        }
    }

    private static void requireClosedCheckIn(Trip trip) {
        if (trip.getStatus() != TripStatus.CHECK_IN_CLOSED) {
            throw new IllegalStateException("Η αναχώρηση απαιτεί κλειστό check-in.");
        }
    }

    private void requireNoSailingBan(Trip trip) {
        if (sailingBanActive.test(trip)) {
            throw new IllegalStateException("Η αναχώρηση δεν επιτρέπεται όσο ισχύει απαγορευτικό απόπλου.");
        }
    }

    private void recordDeparture(String tripCode, Trip trip) {
        try {
            trip.depart();
        } catch (IllegalStateException invalid) {
            throw new IllegalStateException("Το δρομολόγιο δεν μπορεί να αναχωρήσει στην παρούσα κατάσταση.",
                    invalid);
        }
        daos.getTripDAO().save(tripCode, trip);
    }

    public void arrive(String tripCode) {
        PortStaff staff = staff();
        Trip trip = trip(tripCode);
        requirePort(staff, trip.getRoute().getArrivalPort().getPortCode());
        synchronized (trip) {
            synchronized (trip.getShip()) {
                try {
                    trip.arrive();
                } catch (IllegalStateException invalid) {
                    throw new IllegalStateException("Το δρομολόγιο δεν μπορεί να ολοκληρωθεί πριν αναχωρήσει.",
                            invalid);
                }
                daos.getTripDAO().save(tripCode, trip);
            }
        }
        VoyageBookings.update(daos.getBookingDAO(), trip, onNoShow);
    }

    public String assignedPortCode() {
        return staff().getPort().getPortCode();
    }

    private Trip trip(String code) {
        return daos.getTripDAO().findById(code)
                .orElseThrow(() -> new IllegalArgumentException("Το δρομολόγιο δεν βρέθηκε."));
    }

    private PortStaff staff() {
        String username = currentUser.get();
        if (username != null && daos.getUserDAO().findById(username).orElse(null) instanceof PortStaff staff) {
            return staff;
        }
        throw new IllegalStateException("Απαιτείται σύνδεση ως υπάλληλος λιμένα.");
    }

    private static void requirePort(PortStaff staff, String portCode) {
        if (!Objects.equals(staff.getPort().getPortCode(), portCode)) {
            throw new IllegalArgumentException("Το δρομολόγιο δεν εξυπηρετείται από το λιμάνι σου.");
        }
    }
}
