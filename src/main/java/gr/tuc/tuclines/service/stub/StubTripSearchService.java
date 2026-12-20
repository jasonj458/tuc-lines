package gr.tuc.tuclines.service.stub;

import java.time.LocalDate;
import java.util.List;

import gr.tuc.tuclines.interfaces.TripSearchService;

/** Σταθερά δεδομένα επίδειξης για την αναζήτηση του GUI. */
public final class StubTripSearchService implements TripSearchService {
    public static final LocalDate DEMO_DATE = LocalDate.of(2026, 12, 23);

    private record DemoTrip(String code, String routeCode, String origin, String destination) {}

    private static final List<DemoTrip> TRIPS = List.of(
            new DemoTrip("TL101", "CHQ-PIR", "Χανιά", "Πειραιάς"),
            new DemoTrip("TL103", "CHQ-PIR", "Χανιά", "Πειραιάς"),
            new DemoTrip("TL102", "PIR-CHQ", "Πειραιάς", "Χανιά"));

    @Override
    public List<String> findTripCodes(String originPort, String destinationPort, LocalDate departureDate) {
        if (!DEMO_DATE.equals(departureDate)) {
            return List.of();
        }
        return TRIPS.stream()
                .filter(trip -> trip.origin().equals(originPort) && trip.destination().equals(destinationPort))
                .map(DemoTrip::code)
                .toList();
    }

    public String routeCode(String tripCode) {
        return TRIPS.stream().filter(trip -> trip.code().equals(tripCode))
                .map(DemoTrip::routeCode)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown demo trip: " + tripCode));
    }
}
