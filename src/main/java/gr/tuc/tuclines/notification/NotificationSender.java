package gr.tuc.tuclines.notification;

import gr.tuc.tuclines.model.operations.Notification;

/**
 * Κανάλι αποστολής ειδοποίησης (π.χ. email/SMS).
 * Χρησιμοποιείται ως συμβόλαιο για Factory καναλιών, ώστε η επιλογή υλοποίησης
 * να γίνεται χωρίς να γνωρίζει ο καλών τις συγκεκριμένες κλάσεις αποστολής.
 */
public interface NotificationSender {

    /**
     * Αποστέλλει μια ειδοποίηση μέσω του συγκεκριμένου καναλιού.
     *
     * @param notification η ειδοποίηση προς αποστολή
     */
    void send(Notification notification);
}
