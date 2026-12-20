package gr.tuc.tuclines.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import gr.tuc.tuclines.interfaces.NotificationQueryService;
import gr.tuc.tuclines.interfaces.UserDAO;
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
    public List<Notification> myNotifications() {
        String username = currentUsername.get();
        if (username == null) {
            return List.of();
        }
        List<Notification> mine = users.findById(username)
                .filter(user -> user instanceof Customer)
                .map(user -> new ArrayList<>(((Customer) user).getNotifications()))
                .orElseGet(ArrayList::new);
        Comparator<Notification> newestFirst = Comparator.comparing(
                (Notification n) -> n.getSentAt() == null ? LocalDateTime.MAX : n.getSentAt()).reversed();
        mine.sort(newestFirst);
        return mine;
    }
}
