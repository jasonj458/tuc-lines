package gr.tuc.tuclines.notification;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.interfaces.NotificationDAO;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.TripStatusListener;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.NotificationStatus;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Ειδοποιεί τους επιβάτες όταν αλλάζει η κατάσταση ενός δρομολογίου (L10, Observer).
 *
 * <p>Είναι ακροατής ({@link TripStatusListener}) κάθε {@link Trip}: το δρομολόγιο δεν ξέρει ποιος
 * ειδοποιείται ούτε πώς. Για κάθε επιβεβαιωμένη κράτηση πελάτη φτιάχνει μία {@link Notification},
 * τη στέλνει από το κανάλι που προτιμά ο πελάτης και την αποθηκεύει στο {@link NotificationDAO}
 * ως SENT ή, αν το κανάλι αποτύχει, ως FAILED.</p>
 */
public class TripNotifier implements TripStatusListener {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private final BookingDAO bookings;
    private final NotificationDAO notifications;
    private final Map<ChannelType, NotificationChannel> channels;
    private int nextNumber = 1;

    public TripNotifier(BookingDAO bookings, NotificationDAO notifications,
            Map<ChannelType, NotificationChannel> channels) {
        this.bookings = Objects.requireNonNull(bookings, "bookings");
        this.notifications = Objects.requireNonNull(notifications, "notifications");
        this.channels = Map.copyOf(Objects.requireNonNull(channels, "channels"));
    }

    /**
     * Γίνεται ακροατής όλων των δρομολογίων του DAO. Καλείται στην εκκίνηση και ξανά μετά από
     * εισαγωγή νέων δρομολογίων· τα δρομολόγια που ήδη παρακολουθεί δεν διπλοεγγράφονται.
     */
    public void watch(TripDAO trips) {
        for (Trip trip : trips.findAll()) {
            trip.attach(this);
        }
    }

    @Override
    public void onTripStatusChanged(Trip trip, TripStatus previousStatus, TripStatus newStatus) {
        String message = messageFor(trip, previousStatus, newStatus);
        if (message != null) {
            notifyPassengers(trip, message);
        }
    }

    /**
     * Στέλνει το μήνυμα σε κάθε πελάτη με επιβεβαιωμένη κράτηση στο δρομολόγιο.
     * Το καλεί και η πολιτική καιρού για προειδοποιήσεις χωρίς αλλαγή κατάστασης.
     *
     * @return οι ειδοποιήσεις που δημιουργήθηκαν (SENT ή FAILED)
     */
    public synchronized List<Notification> notifyPassengers(Trip trip, String message) {
        List<Notification> created = new ArrayList<>();
        for (Booking booking : bookings.findAll()) {
            if (booking.getTrip() != trip || booking.getStatus() != BookingStatus.CONFIRMED) {
                continue;
            }
            Customer customer = booking.getCustomer();
            if (customer != null) {
                ChannelType type = switch (customer.getNotificationChannel() == null
                        ? ChannelType.IN_APP : customer.getNotificationChannel()) {
                    case EMAIL -> hasText(customer.getEmail()) ? ChannelType.EMAIL : ChannelType.IN_APP;
                    case SMS -> hasText(customer.getPhone())
                            ? ChannelType.SMS
                            : (hasText(customer.getEmail()) && channels.containsKey(ChannelType.EMAIL)
                                    ? ChannelType.EMAIL : ChannelType.IN_APP);
                    case IN_APP -> ChannelType.IN_APP;
                };
                if (!channels.containsKey(type)) {
                    type = ChannelType.IN_APP;
                }
                Notification notification = new Notification(newId(), type, message, NotificationStatus.PENDING);
                notification.setCustomer(customer);
                notification.setTrip(trip);
                send(notification);
                notifications.save(notification.getNotificationId(), notification);
                created.add(notification);
            } else if (booking.getAgency() != null && channels.containsKey(ChannelType.IN_APP)) {
                Notification notification = new Notification(newId(), ChannelType.IN_APP, message,
                        NotificationStatus.PENDING);
                notification.setAgency(booking.getAgency());
                notification.setTrip(trip);
                send(notification);
                notifications.save(notification.getNotificationId(), notification);
                created.add(notification);
            }
        }
        return created;
    }

    /** Επαναλαμβάνει όσες ειδοποιήσεις έμειναν PENDING ή FAILED μετά από επανεκκίνηση (FR-NT-008). */
    public synchronized List<Notification> retryUnsent() {
        List<Notification> retried = new ArrayList<>();
        for (Notification notification : notifications.findAll()) {
            if (notification.getStatus() == NotificationStatus.SENT) {
                continue;
            }
            send(notification);
            notifications.save(notification.getNotificationId(), notification);
            retried.add(notification);
        }
        return retried;
    }

    /** Αποτυχία ενός καναλιού δεν σταματά τις υπόλοιπες ειδοποιήσεις: η ειδοποίηση μένει FAILED. */
    private void send(Notification notification) {
        NotificationChannel channel = channels.get(notification.getChannel());
        if (channel == null) {
            notification.setStatus(NotificationStatus.FAILED);
            return;
        }
        try {
            channel.send(notification);
            notification.setSentAt(SystemClock.getInstance().now());
            notification.setStatus(NotificationStatus.SENT);
        } catch (RuntimeException failure) {
            notification.setStatus(NotificationStatus.FAILED);
        }
    }

    /** Το μήνυμα για κάθε αλλαγή που ενδιαφέρει τον επιβάτη· null για τις υπόλοιπες (π.χ. άνοιγμα check-in). */
    public static String messageFor(Trip trip, TripStatus previousStatus, TripStatus newStatus) {
        String code = trip.getTripCode();
        switch (newStatus) {
            case DELAYED:
                return "Το δρομολόγιο " + code + " καθυστερεί. Νέα ώρα αναχώρησης: "
                        + trip.getDepartureDateTime().format(TIME) + ".";
            case CANCELLED:
                return "Το δρομολόγιο " + code + " ακυρώθηκε (" + trip.getCancellationReason()
                        + "). Δικαιούστε πλήρη επιστροφή του ποσού.";
            case DEPARTED:
                return "Το δρομολόγιο " + code + " αναχώρησε.";
            default:
                // Μόνο όταν η ώρα γύρισε πράγματι στην αρχική (όχι π.χ. κλείσιμο check-in σε καθυστέρηση).
                if (previousStatus == TripStatus.DELAYED
                        && trip.getDepartureDateTime().equals(trip.getOriginalDepartureDateTime())) {
                    return "Το δρομολόγιο " + code + " επιστρέφει στην αρχική ώρα αναχώρησης "
                            + trip.getDepartureDateTime().format(TIME) + ".";
                }
                return null;
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String newId() {
        String id;
        do {
            id = "N" + nextNumber++;
        } while (notifications.findById(id).isPresent());
        return id;
    }
}
