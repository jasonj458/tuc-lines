package gr.tuc.tuclines.dao.json;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.NotificationDAO;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.NotificationStatus;
import gr.tuc.tuclines.model.users.Customer;

/** Μόνιμη αποθήκευση ειδοποιήσεων σε JSON, ώστε όσες απέτυχαν να συνεχίζουν μετά από επανεκκίνηση. */
final class JsonNotificationDAO implements NotificationDAO {
    private final JsonSnapshots<Snapshot> file;
    private final NotificationDAO runtime = new InMemoryDAOFactory().getNotificationDAO();

    JsonNotificationDAO(Path path, UserDAO users, AgencyDAO agencies, TripDAO trips) {
        file = new JsonSnapshots<>(path, Snapshot.class, Snapshot::id);
        for (Snapshot entry : file.findAll()) {
            var notification = new Notification(entry.id(), entry.channel(), entry.message(), entry.status());
            notification.setSentAt(entry.sentAt());
            if (entry.customer() != null) {
                users.findById(entry.customer())
                        .filter(Customer.class::isInstance)
                        .map(Customer.class::cast)
                        .ifPresent(notification::setCustomer);
            } else if (entry.agency() != null) {
                agencies.findById(entry.agency()).ifPresent(notification::setAgency);
            }
            if (entry.trip() != null) {
                trips.findById(entry.trip()).ifPresent(notification::setTrip);
            }
            runtime.save(entry.id(), notification);
        }
    }

    @Override
    public Optional<Notification> findById(String notificationId) {
        return runtime.findById(notificationId);
    }

    @Override
    public List<Notification> findAll() {
        return runtime.findAll();
    }

    @Override
    public synchronized void save(String notificationId, Notification notification) {
        String customer = notification.getCustomer() == null ? null : notification.getCustomer().getUsername();
        String agency = notification.getAgency() == null ? null : notification.getAgency().getAgencyCode();
        String trip = notification.getTrip() == null ? null : notification.getTrip().getTripCode();
        runtime.save(notificationId, notification);
        file.save(notificationId, new Snapshot(notification.getNotificationId(), notification.getChannel(),
                notification.getMessage(), notification.getSentAt(), notification.getStatus(),
                customer, agency, trip));
    }

    @Override
    public synchronized void delete(String notificationId) {
        file.delete(notificationId);
        runtime.delete(notificationId);
    }

    private record Snapshot(String id, ChannelType channel, String message, LocalDateTime sentAt,
            NotificationStatus status, String customer, String agency, String trip) { }
}
