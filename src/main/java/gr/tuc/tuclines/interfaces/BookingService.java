package gr.tuc.tuclines.interfaces;

import java.util.List;

import gr.tuc.tuclines.model.network.SeatCategory;

/**
 * Κύκλος ζωής κράτησης: δημιουργία με δέσμευση θέσεων και κλείδωμα τιμής,
 * έκδοση εισιτηρίων, ακύρωση και τροποποίηση.
 */
public interface BookingService {

    /**
     * Δημιουργεί κράτηση σε εκκρεμότητα δεσμεύοντας θέσεις και κλειδώνοντας την τιμή.
     *
     * @param request το αίτημα της κράτησης
     * @return η κράτηση σε εκκρεμότητα με δέσμευση και τιμή
     * @throws BookingException αν δεν υπάρχει διαθεσιμότητα ή το αίτημα είναι άκυρο
     */
    PendingBooking createBooking(BookingRequest request) throws BookingException;

    /**
     * Εκδίδει τα εισιτήρια αφού εγκριθεί η πληρωμή.
     *
     * @param bookingCode ο κωδικός της κράτησης
     * @param payment     το αίτημα πληρωμής
     * @return η επιβεβαιωμένη κράτηση με τους αριθμούς εισιτηρίων
     * @throws BookingException αν η κράτηση δεν βρεθεί, έχει λήξει ή η πληρωμή αποτύχει
     */
    BookingConfirmation confirmBooking(String bookingCode, PaymentRequest payment) throws BookingException;

    /**
     * Ακυρώνει ολόκληρη ή μέρος κράτησης και επιστρέφει το ποσό επιστροφής.
     *
     * @param bookingCode  ο κωδικός της κράτησης
     * @param ticketNumbers οι αριθμοί εισιτηρίων προς ακύρωση· κενή λίστα σημαίνει ολόκληρη την κράτηση
     * @return η ανάλυση της επιστροφής
     * @throws BookingException αν η κράτηση δεν βρεθεί ή δεν επιτρέπεται ακύρωση
     */
    CancellationQuote cancelBooking(String bookingCode, List<String> ticketNumbers) throws BookingException;

    /**
     * Διορθώνει δωρεάν το ονοματεπώνυμο επιβάτη (τυπογραφικό λάθος).
     *
     * @param bookingCode  ο κωδικός της κράτησης
     * @param ticketNumber ο αριθμός του εισιτηρίου
     * @param newFullName  το νέο ονοματεπώνυμο
     * @return η ενημερωμένη σύνοψη της κράτησης
     * @throws BookingException αν η κράτηση δεν έχει εκδοθεί ή το εισιτήριο δεν βρεθεί
     */
    BookingSummary renamePassenger(String bookingCode, String ticketNumber, String newFullName) throws BookingException;

    /**
     * Υπολογίζει τη διαφορά τιμής για αλλαγή κατηγορίας θέσης.
     *
     * @param bookingCode  ο κωδικός της κράτησης
     * @param ticketNumber ο αριθμός του εισιτηρίου
     * @param newCategory  η ζητούμενη κατηγορία θέσης
     * @return η διαφορά τιμής με φορά χρέωσης ή επιστροφής
     * @throws BookingException αν η κράτηση δεν έχει εκδοθεί ή το εισιτήριο δεν βρεθεί
     */
    PriceDifference quoteCategoryChange(String bookingCode, String ticketNumber, SeatCategory newCategory)
            throws BookingException;

    /**
     * Διακανονίζει τυχόν διαφορά και εφαρμόζει την αλλαγή μόνο μετά την επιτυχία.
     *
     * @param bookingCode  ο κωδικός της κράτησης
     * @param ticketNumber ο αριθμός του εισιτηρίου
     * @param newCategory  η νέα κατηγορία θέσης
     * @return η ενημερωμένη σύνοψη της κράτησης
     * @throws BookingException αν η κράτηση δεν έχει εκδοθεί ή το εισιτήριο δεν βρεθεί
     */
    BookingSummary changeCategory(String bookingCode, String ticketNumber, SeatCategory newCategory)
            throws BookingException;

    /**
     * Ξεκλειδώνει κράτηση με αβέβαιη συναλλαγή (PAYMENT_UNRESOLVED), αφού ο πάροχος
     * επιβεβαιώσει ότι η συναλλαγή δεν μετέφερε χρήματα. Αν η κράτηση δεν είναι
     * κλειδωμένη, δεν κάνει τίποτα.
     *
     * @param bookingCode ο κωδικός της κράτησης
     * @throws BookingException με PAYMENT_UNRESOLVED αν ο πάροχος δεν το επιβεβαίωσε ακόμα
     */
    void reconcilePayment(String bookingCode) throws BookingException;
}
