package gr.tuc.tuclines.interfaces;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Διαθεσιμότητα και προσωρινή δέσμευση θέσεων ανά δρομολόγιο.
 */
public interface InventoryService {

    /**
     * Επιστρέφει τις διαθέσιμες θέσεις και θέσεις γκαράζ του δρομολογίου.
     *
     * @param tripCode ο κωδικός του δρομολογίου
     * @return η διαθεσιμότητα, ποτέ {@code null}
     * @throws BookingException αν το δρομολόγιο δεν βρεθεί ή δεν επιτρέπεται έλεγχος
     */
    Availability availability(String tripCode) throws BookingException;

    /**
     * Δεσμεύει προσωρινά τις ζητούμενες θέσεις για πέντε λεπτά.
     *
     * @param tripCode ο κωδικός του δρομολογίου
     * @param request  οι θέσεις και τα οχήματα που ζητούνται
     * @return η δέσμευση με την ώρα λήξης της
     * @throws BookingException αν δεν υπάρχει επαρκής διαθεσιμότητα ή οι πωλήσεις είναι κλειστές
     */
    default Hold hold(String tripCode, InventoryRequest request) throws BookingException {
        return hold(tripCode, request, LocalDateTime.MAX);
    }

    /** Δεσμεύει θέσεις για έως πέντε λεπτά και μέχρι το δοσμένο χρονικό όριο. */
    default Hold hold(String tripCode, InventoryRequest request, LocalDateTime latestExpiry) throws BookingException {
        return hold(tripCode, request, Duration.ofMinutes(5), latestExpiry);
    }

    /**
     * Δεσμεύει θέσεις για τη δοσμένη διάρκεια και μέχρι το χρονικό όριο. Οι πελάτες έχουν
     * πέντε λεπτά· οι δεσμεύσεις πρακτορείων (RESERVE) κρατούν περισσότερο.
     */
    Hold hold(String tripCode, InventoryRequest request, Duration duration, LocalDateTime latestExpiry)
            throws BookingException;

    /**
     * Αποδεσμεύει αμέσως τις θέσεις μιας δέσμευσης.
     *
     * @param holdId το αναγνωριστικό της δέσμευσης
     * @throws BookingException αν η δέσμευση δεν βρεθεί
     */
    void release(String holdId) throws BookingException;

    /** Τοπική ενέργεια που αποτυγχάνει με εξαίρεση αν δεν εγκριθεί η συναλλαγή. */
    @FunctionalInterface
    interface Settlement {
        void run() throws BookingException;
    }

    /**
     * Ελέγχει τη χωρητικότητα πριν από τη συναλλαγή και οριστικοποιεί τις θέσεις
     * μόνο μετά την επιτυχία της. Κενό αποτέλεσμα σημαίνει πλήρη ακύρωση.
     * Η ενέργεια πρέπει να εκτελεστεί μία φορά και πριν από τη μεταβολή των θέσεων.
     */
    void settle(String holdId, Optional<InventoryRequest> remaining,
            Settlement settlement) throws BookingException;
}
