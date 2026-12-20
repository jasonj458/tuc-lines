package gr.tuc.tuclines.interfaces;

import java.util.List;

import gr.tuc.tuclines.model.operations.Notification;

/** UC-09. Το ιστορικό ειδοποιήσεων περιορίζεται στον πελάτη της ενεργής συνεδρίας. */
public interface NotificationQueryService {

    /** Οι ειδοποιήσεις του συνδεδεμένου πελάτη, οι πιο πρόσφατες πρώτες. */
    List<Notification> myNotifications();
}
