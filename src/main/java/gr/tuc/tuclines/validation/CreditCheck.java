package gr.tuc.tuclines.validation;

import gr.tuc.tuclines.model.users.AgencyRequestType;

import java.util.Optional;
import java.util.Set;

/**
 * 5ος κρίκος: η πίστωση του πρακτορείου φτάνει για το ποσό. Μόνο στην έκδοση (ISSUE),
 * όταν η δέσμευση γίνεται εισιτήρια και χρεώνεται το wallet (UC-31).
 * Ο έλεγχος και η χρέωση πρέπει να γίνονται μαζί στο service (Agency.tryDebit), αλλιώς
 * δύο αιτήματα που χωράνε το καθένα μόνο του θα περνούσαν και τα δύο.
 */
public class CreditCheck extends RequestCheck {

    @Override
    protected Set<AgencyRequestType> appliesTo() {
        return Set.of(AgencyRequestType.ISSUE);
    }

    @Override
    protected Optional<String> test(RequestFacts facts) {
        if (facts.amount().signum() <= 0) {
            return reject("Μη έγκυρο ποσό");
        }
        return facts.amount().compareTo(facts.availableCredit()) <= 0 ? Optional.empty() : reject("Ξεπερνά το όριο πίστωσης");
    }
}
