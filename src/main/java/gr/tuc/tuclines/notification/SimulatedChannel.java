package gr.tuc.tuclines.notification;

import java.util.ArrayList;
import java.util.List;

import gr.tuc.tuclines.model.operations.Notification;

/**
 * Κανάλι προσομοίωσης (email, SMS ή μέσα στην εφαρμογή): δεν στέλνει τίποτα έξω,
 * απλώς κρατά τις ειδοποιήσεις για να τις δείξει το GUI. Νέο πραγματικό κανάλι
 * προστίθεται υλοποιώντας το {@link NotificationChannel}, χωρίς αλλαγή αλλού.
 */
public class SimulatedChannel implements NotificationChannel {

    private final List<Notification> sent = new ArrayList<>();

    @Override
    public synchronized void send(Notification notification) {
        sent.add(notification);
    }

    /** Οι ειδοποιήσεις που «στάλθηκαν» από αυτό το κανάλι, με τη σειρά αποστολής. */
    public synchronized List<Notification> sent() {
        return List.copyOf(sent);
    }
}
