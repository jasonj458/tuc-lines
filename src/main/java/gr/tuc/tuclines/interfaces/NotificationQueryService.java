package gr.tuc.tuclines.interfaces;

import java.util.List;

import java.time.LocalDateTime;

import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.NotificationStatus;

/** UC-09. Το ιστορικό ειδοποιήσεων περιορίζεται στον πελάτη της ενεργής συνεδρίας. */
public interface NotificationQueryService {

    /**
     * Μία ειδοποίηση όπως τη βλέπει το GUI: αντίγραφο των στοιχείων που εμφανίζονται, ώστε να μη
     * δίνουμε πρόσβαση στο δρομολόγιο και στους άλλους επιβάτες του (tripCode null αν δεν αφορά δρομολόγιο).
     */
    record NotificationView(String id, ChannelType channel, String message, LocalDateTime sentAt,
            NotificationStatus status, String tripCode) { }

    /** Οι ειδοποιήσεις του συνδεδεμένου πελάτη, οι πιο πρόσφατες πρώτες. */
    List<NotificationView> myNotifications();
}
