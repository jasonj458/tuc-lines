package gr.tuc.tuclines.validation;

import gr.tuc.tuclines.model.users.AgencyRequestType;

import java.util.Optional;
import java.util.Set;

/**
 * 2ος κρίκος: η κράτηση ανήκει στο πρακτορείο που στέλνει το αίτημα. Για έκδοση και ακύρωση,
 * που αφορούν υπάρχουσα κράτηση. Ένα πρακτορείο δεν πρέπει να αλλάζει κρατήσεις άλλου.
 */
public class BookingOwnerCheck extends RequestCheck {

    @Override
    protected Set<AgencyRequestType> appliesTo() {
        return Set.of(AgencyRequestType.ISSUE, AgencyRequestType.CANCEL);
    }

    @Override
    protected Optional<String> test(RequestFacts facts) {
        return facts.ownsBooking() ? Optional.empty() : reject("Η κράτηση δεν ανήκει στο πρακτορείο");
    }
}
