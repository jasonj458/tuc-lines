package gr.tuc.tuclines.dao.memory;

import gr.tuc.tuclines.interfaces.NotificationDAO;
import gr.tuc.tuclines.model.operations.Notification;

/** In-memory {@link NotificationDAO}. */
final class InMemoryNotificationDAO extends InMemoryDAO<Notification> implements NotificationDAO {
}
