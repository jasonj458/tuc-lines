package gr.tuc.tuclines.service.stub;

import java.time.LocalDate;
import java.util.List;

import gr.tuc.tuclines.interfaces.TripSearchService;

/** Σταθερά δεδομένα επίδειξης για την αναζήτηση του GUI. */
public final class StubTripSearchService implements TripSearchService {
    public static final LocalDate DEMO_DATE = LocalDate.of(2026, 12, 23);

    @Override
    public List<String> findTripCodes(String originPort, String destinationPort, LocalDate departureDate) {
        if (!DEMO_DATE.equals(departureDate)) {
            return List.of();
        }
        if ("Χανιά".equals(originPort) && "Πειραιάς".equals(destinationPort)) {
            return List.of("TL101", "TL103");
        }
        if ("Πειραιάς".equals(originPort) && "Χανιά".equals(destinationPort)) {
            return List.of("TL102");
        }
        return List.of();
    }
}
