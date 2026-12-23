package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.model.booking.PassengerCategory;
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

    default PendingBooking resumePending(String bookingCode, String customer) throws BookingException {
        throw new BookingException("Η προσωρινή κράτηση δεν είναι διαθέσιμη.", BookingException.Reason.BOOKING_NOT_FOUND);
    }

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

    default CancellationPreview previewCancellation(String bookingCode, List<String> ticketNumbers)
            throws BookingException {
        throw new BookingException("Η προεπισκόπηση ακύρωσης δεν είναι διαθέσιμη.",
                BookingException.Reason.NOT_CANCELLABLE);
    }

    default CancellationQuote cancelBooking(String bookingCode, List<String> ticketNumbers,
            CancellationPreview accepted) throws BookingException {
        return cancelBooking(bookingCode, ticketNumbers, accepted.extraCharge());
    }

    /** Πρόσθετη χρέωση που απαιτεί επιβεβαίωση πριν από μερική ακύρωση ομαδικής κράτησης. */
    default BigDecimal cancellationCharge(String bookingCode, List<String> ticketNumbers) throws BookingException {
        return BigDecimal.ZERO;
    }

    /** Η διεπαφή υποβάλλει την πρόσθετη χρέωση που αποδέχτηκε ο πελάτης. */
    default CancellationQuote cancelBooking(String bookingCode, List<String> ticketNumbers, BigDecimal acceptedCharge)
            throws BookingException {
        return cancelBooking(bookingCode, ticketNumbers);
    }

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
     * Διακανονίζει τη διαφορά που επιβεβαίωσε ο πελάτης και εφαρμόζει την αλλαγή.
     * Αν η διαφορά έχει αλλάξει, απαιτείται νέα επιβεβαίωση πριν από οποιαδήποτε συναλλαγή.
     *
     * @param acceptedQuote η διαφορά που δέχτηκε ο πελάτης από το {@link #quoteCategoryChange}
     * @return η ενημερωμένη σύνοψη της κράτησης
     * @throws BookingException με PRICE_CHANGED αν η διαφορά έχει αλλάξει
     */
    BookingSummary changeCategory(PriceDifference acceptedQuote) throws BookingException;

    default PriceDifference quotePassengerCategoryChange(String bookingCode, String ticketNumber,
            PassengerCategory newCategory, String discountDocumentNumber) throws BookingException {
        throw new BookingException("Η αλλαγή κατηγορίας επιβάτη δεν είναι διαθέσιμη.",
                BookingException.Reason.NOT_MODIFIABLE);
    }

    default BookingSummary changePassengerCategory(String bookingCode, String ticketNumber,
            PassengerCategory newCategory, String discountDocumentNumber, BigDecimal acceptedDue)
            throws BookingException {
        throw new BookingException("Η αλλαγή κατηγορίας επιβάτη δεν είναι διαθέσιμη.",
                BookingException.Reason.NOT_MODIFIABLE);
    }

    /**
     * Ελέγχει την αβέβαιη πληρωμή στον πάροχο. Επιβεβαιωμένη χρέωση οδηγεί σε έκδοση
     * όσο ισχύει η αρχική κράτηση, ή σε αντιλογισμό όταν δεν μπορεί να εκδοθεί εισιτήριο.
     *
     * @param bookingCode ο κωδικός της κράτησης
     * @throws BookingException με PAYMENT_UNRESOLVED αν ο πάροχος δεν το επιβεβαίωσε ακόμα
     */
    void reconcilePayment(String bookingCode) throws BookingException;

    default Optional<BookingConfirmation> reconcileBookingPayment(String bookingCode) throws BookingException {
        reconcilePayment(bookingCode);
        return Optional.empty();
    }
}
