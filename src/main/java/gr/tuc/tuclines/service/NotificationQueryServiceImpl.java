package gr.tuc.tuclines.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import gr.tuc.tuclines.interfaces.NotificationQueryService;
import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.users.Customer;

/** Ιστορικό ειδοποιήσεων (UC-09): μόνο οι ειδοποιήσεις του πελάτη της ενεργής συνεδρίας. */
public class NotificationQueryServiceImpl implements NotificationQueryService {

    private final Supplier<String> currentUsername;
    private final UserDAO users;

    public NotificationQueryServiceImpl(Supplier<String> currentUsername, UserDAO users) {
        this.currentUsername = Objects.requireNonNull(currentUsername, "currentUsername");
        this.users = Objects.requireNonNull(users, "users");
    }

    /** Οι πιο πρόσφατες πρώτες· όσες δεν έχουν ώρα αποστολής (σε αναμονή) πρώτες από όλες. Κενή λίστα χωρίς συνεδρία πελάτη. */
    @Override
    public List<NotificationView> myNotifications() {
        String username = currentUsername.get();
        if (username == null || username.isBlank()) {
            return List.of();
        }
        List<NotificationView> views = new ArrayList<>();
        Customer customer = users.findById(username)
                .filter(user -> user instanceof Customer)
                .map(user -> (Customer) user)
                .orElse(null);
        if (customer != null) {
            // Αντιγράφουμε τα στοιχεία μία φορά (snapshot): η ταξινόμηση δεν επηρεάζεται αν στείλει κάτι η προσομοίωση.
            for (Notification n : customer.getNotifications()) {
                Trip trip = n.getTrip();
                views.add(new NotificationView(n.getNotificationId(), n.getChannel(), n.getMessage(),
                        n.getSentAt(), n.getStatus(), trip == null ? null : trip.getTripCode()));
            }
        }
        views.sort(Comparator.comparing(
                (NotificationView v) -> v.sentAt() == null ? LocalDateTime.MAX : v.sentAt()).reversed());
        return views;
    }
}
