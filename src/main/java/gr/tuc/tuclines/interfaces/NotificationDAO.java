package gr.tuc.tuclines.interfaces;

import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.operations.Notification;

/**
 * Αποθήκευση και ανάκτηση ειδοποιήσεων, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 */
public interface NotificationDAO {

    /** Επιστρέφει την ειδοποίηση με αναγνωριστικό {@code notificationId}, αν υπάρχει. */
    Optional<Notification> findById(String notificationId);

    /** Επιστρέφει όλες τις ειδοποιήσεις με τη σειρά εισαγωγής. */
    List<Notification> findAll();

    /** Αποθηκεύει ή αντικαθιστά την ειδοποίηση με κλειδί {@code notificationId}. */
    void save(String notificationId, Notification notification);

    /** Διαγράφει την ειδοποίηση με αναγνωριστικό {@code notificationId}, αν υπάρχει. */
    void delete(String notificationId);
}
