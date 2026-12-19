package gr.tuc.tuclines.validation;

import gr.tuc.tuclines.model.users.AgencyRequestType;

import java.util.Optional;
import java.util.Set;

/** 4ος κρίκος: το αίτημα ζητά θετικό αριθμό θέσεων και υπάρχουν αρκετές. Μόνο στη δέσμευση (RESERVE). */
public class SeatsAvailableCheck extends RequestCheck {

    @Override
    protected Set<AgencyRequestType> appliesTo() {
        return Set.of(AgencyRequestType.RESERVE);
    }

    @Override
    protected Optional<String> test(RequestFacts facts) {
        if (facts.seatsRequested() <= 0) {
            return reject("Μη έγκυρος αριθμός θέσεων");
        }
        return facts.seatsRequested() <= facts.seatsAvailable() ? Optional.empty() : reject("Δεν υπάρχουν αρκετές θέσεις");
    }
}
