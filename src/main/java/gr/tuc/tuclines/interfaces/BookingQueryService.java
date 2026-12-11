package gr.tuc.tuclines.interfaces;

import java.util.List;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.Ticket;

/** UC-04. Οι αναγνώσεις περιορίζονται στον πελάτη της ενεργής συνεδρίας. */
public interface BookingQueryService {
    /** Επιστρέφει τις κρατήσεις του συνδεδεμένου πελάτη. */
    List<Booking> myBookings();

    /** Επιστρέφει τα εισιτήρια της κράτησης μόνο εφόσον ανήκει στον πελάτη. */
    List<Ticket> myTickets(String bookingCode);
}
