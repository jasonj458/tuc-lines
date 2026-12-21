package gr.tuc.tuclines.service;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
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
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.simulation.SystemClock;

/** Έλεγχος μεμονωμένων εισιτηρίων και καταγραφή κίνησης στο λιμάνι του υπαλλήλου. */
public final class PortOperationsService {
    private final DAOFactory daos;
    private final Supplier<String> currentUser;
    private final SystemConfig config;
    private final BooleanSupplier weatherKnown;
    private final BiConsumer<Booking, List<Ticket>> onNoShow;

    public PortOperationsService(DAOFactory daos, Supplier<String> currentUser, SystemConfig config) {
        this(daos, currentUser, config, () -> true, (booking, noShows) -> { });
    }

    public PortOperationsService(DAOFactory daos, Supplier<String> currentUser, SystemConfig config,
            BooleanSupplier weatherKnown) {
        this(daos, currentUser, config, weatherKnown, (booking, noShows) -> { });
    }

    public PortOperationsService(DAOFactory daos, Supplier<String> currentUser, SystemConfig config,
            BooleanSupplier weatherKnown, BiConsumer<Booking, List<Ticket>> onNoShow) {
        this.daos = daos;
        this.currentUser = currentUser;
        this.config = config;
        this.weatherKnown = Objects.requireNonNull(weatherKnown, "weatherKnown");
        this.onNoShow = Objects.requireNonNull(onNoShow, "onNoShow");
    }

    public synchronized void checkIn(String bookingCode, String ticketNumber, String document, String proof) {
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
                var ticket = booking.getTickets().stream().filter(t -> t.getTicketNumber().equals(ticketNumber))
                        .findFirst().orElseThrow(() -> new IllegalArgumentException("Το εισιτήριο δεν βρέθηκε."));
                if (ticket.getStatus() != TicketStatus.ACTIVE || ticket.isCheckedIn()) {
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
                                || !vehicle.getDriver().isCheckedIn())) {
                    throw new IllegalArgumentException("Έλεγξε την πινακίδα και το check-in του οδηγού.");
                }
                ticket.checkIn();
                daos.getBookingDAO().save(bookingCode, booking);
            }
        }
    }

    public void depart(String tripCode) {
        PortStaff staff = staff();
        Trip trip = trip(tripCode);
        requirePort(staff, trip.getRoute().getDeparturePort().getPortCode());
        synchronized (trip) {
            var now = SystemClock.getInstance().now();
            if (now.isBefore(trip.getDepartureDateTime())) {
                throw new IllegalStateException("Η ώρα αναχώρησης δεν έχει φτάσει.");
            }
            if (!weatherKnown.getAsBoolean()) {
                throw new IllegalStateException("Η αναχώρηση δεν επιτρέπεται χωρίς επιβεβαιωμένο δελτίο καιρού.");
            }
            if (!TripReadiness.isReady(trip, daos.getTripDAO().findAll(), now)) {
                throw new IllegalStateException("Το πλοίο βρίσκεται ακόμη σε χρόνο προετοιμασίας.");
            }
            trip.refreshCheckIn(config);
            try {
                trip.depart();
            } catch (IllegalStateException invalid) {
                throw new IllegalStateException("Το δρομολόγιο δεν μπορεί να αναχωρήσει στην παρούσα κατάσταση.",
                        invalid);
            }
            daos.getTripDAO().save(tripCode, trip);
        }
        VoyageBookings.update(daos.getBookingDAO(), trip, onNoShow);
    }

    public void arrive(String tripCode) {
        PortStaff staff = staff();
        Trip trip = trip(tripCode);
        requirePort(staff, trip.getRoute().getArrivalPort().getPortCode());
        synchronized (trip) {
            try {
                trip.arrive();
            } catch (IllegalStateException invalid) {
                throw new IllegalStateException("Το δρομολόγιο δεν μπορεί να ολοκληρωθεί πριν αναχωρήσει.",
                        invalid);
            }
            daos.getTripDAO().save(tripCode, trip);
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
