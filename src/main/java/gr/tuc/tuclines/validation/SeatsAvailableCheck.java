package gr.tuc.tuclines.validation;

import gr.tuc.tuclines.model.users.AgencyRequestType;

import java.util.Optional;
import java.util.Set;

/** 3ος κρίκος: υπάρχουν αρκετές θέσεις. Μόνο στη δέσμευση (RESERVE), που ζητά νέες θέσεις. */
public class SeatsAvailableCheck extends RequestCheck {

    @Override
    protected Set<AgencyRequestType> appliesTo() {
        return Set.of(AgencyRequestType.RESERVE);
    }

    @Override
    protected Optional<String> test(RequestFacts facts) {
        return facts.seatsRequested() <= facts.seatsAvailable() ? Optional.empty() : reject("Δεν υπάρχουν αρκετές θέσεις");
    }
}
