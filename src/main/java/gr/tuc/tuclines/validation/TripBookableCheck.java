package gr.tuc.tuclines.validation;

import gr.tuc.tuclines.model.users.AgencyRequestType;

import java.util.Optional;
import java.util.Set;

/**
 * 3ος κρίκος: το δρομολόγιο δέχεται νέες πωλήσεις (RESERVE, ISSUE). Δεν αφορά την ακύρωση, που
 * επιτρέπεται και για δρομολόγιο που έχει αναχωρήσει (επιστροφή χρημάτων), ούτε την εξόφληση.
 * Το αν επιτρέπεται η ακύρωση ακόμα (πριν κλείσει το check-in) το ελέγχει η Booking.cancel().
 */
public class TripBookableCheck extends RequestCheck {

    @Override
    protected Set<AgencyRequestType> appliesTo() {
        return Set.of(AgencyRequestType.RESERVE, AgencyRequestType.ISSUE);
    }

    @Override
    protected Optional<String> test(RequestFacts facts) {
        return facts.tripBookable() ? Optional.empty() : reject("Το δρομολόγιο δεν είναι διαθέσιμο");
    }
}
