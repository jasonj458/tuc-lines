package gr.tuc.tuclines.notification;

import gr.tuc.tuclines.model.operations.Notification;

/**
 * Κανάλι προσομοίωσης email, SMS ή ειδοποίησης μέσα στην εφαρμογή.
 * Χρησιμοποιείται ως συμβόλαιο για Factory καναλιών, ώστε η επιλογή υλοποίησης
 * να γίνεται χωρίς να γνωρίζει ο καλών τις συγκεκριμένες κλάσεις αποστολής.
 */
public interface NotificationChannel {

    /**
     * Καταγράφει την ειδοποίηση για εμφάνιση στο GUI, χωρίς εξωτερική αποστολή.
     *
     * @param notification η ειδοποίηση προς αποστολή
     */
    void send(Notification notification);
}
