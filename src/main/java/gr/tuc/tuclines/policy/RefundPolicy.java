package gr.tuc.tuclines.policy;

import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.network.Trip;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Strategy: πόσα χρήματα επιστρέφονται όταν ακυρώνεται ένα εισιτήριο.
 *
 * Πρόβλημα που λύνει: η επιστροφή εξαρτάται από κανόνες της εταιρείας που αλλάζουν
 * (ποσοστά ανά χρόνο, ακύρωση από την εταιρεία). Κάθε κανόνας είναι μία κλάση,
 * και ο κώδικας ακυρώσεων καλεί απλώς refund(...) χωρίς να ξέρει ποιος ισχύει.
 */
public interface RefundPolicy {

    /**
     * @param ticket το εισιτήριο που ακυρώνεται
     * @param trip   το δρομολόγιό του
     * @param now    η ώρα της ακύρωσης (από το SystemClock)
     * @return το ποσό που επιστρέφεται στον πελάτη, από 0 έως την τελική τιμή του εισιτηρίου
     */
    BigDecimal refund(Ticket ticket, Trip trip, LocalDateTime now);
}
