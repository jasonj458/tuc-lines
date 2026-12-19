package gr.tuc.tuclines.validation;

import gr.tuc.tuclines.model.users.AgencyRequestType;

import java.util.Optional;
import java.util.Set;

/** 1ος κρίκος: το πρακτορείο υπάρχει. Ισχύει για όλα τα αιτήματα. */
public class AgencyExistsCheck extends RequestCheck {

    @Override
    protected Set<AgencyRequestType> appliesTo() {
        return Set.of(AgencyRequestType.values());
    }

    @Override
    protected Optional<String> test(RequestFacts facts) {
        return facts.agencyExists() ? Optional.empty() : reject("Άγνωστο πρακτορείο");
    }
}
