package gr.tuc.tuclines.validation;

import gr.tuc.tuclines.model.users.AgencyRequestType;

import java.util.Optional;
import java.util.Set;

/** 2ος κρίκος: το δρομολόγιο ισχύει. Δεν αφορά την εξόφληση (SETTLEMENT), που δεν έχει δρομολόγιο. */
public class TripBookableCheck extends RequestCheck {

    @Override
    protected Set<AgencyRequestType> appliesTo() {
        return Set.of(AgencyRequestType.RESERVE, AgencyRequestType.ISSUE, AgencyRequestType.CANCEL);
    }

    @Override
    protected Optional<String> test(RequestFacts facts) {
        return facts.tripBookable() ? Optional.empty() : reject("Το δρομολόγιο δεν είναι διαθέσιμο");
    }
}
