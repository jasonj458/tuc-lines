package gr.tuc.tuclines.service;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.RouteDAO;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.TripSearchService;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

/**
 * Αναζήτηση δρομολογίων (UC-07): γραμμές από το {@link RouteDAO} με τα ζητούμενα λιμάνια,
 * δρομολόγια της ημέρας από το {@link TripDAO}, με σειρά αναχώρησης.
 */
public class TripSearchServiceImpl implements TripSearchService {

    private final RouteDAO routes;
    private final TripDAO trips;

    public TripSearchServiceImpl(RouteDAO routes, TripDAO trips) {
        this.routes = Objects.requireNonNull(routes, "routes");
        this.trips = Objects.requireNonNull(trips, "trips");
    }

    /**
     * @param originPort      ο κωδικός του λιμανιού αναχώρησης
     * @param destinationPort ο κωδικός του λιμανιού άφιξης
     * @return οι κωδικοί των δρομολογίων της ημέρας, χωρίς τα ακυρωμένα· κενή λίστα αν δεν βρεθεί κανένα
     */
    @Override
    public List<String> findTripCodes(String originPort, String destinationPort, LocalDate departureDate) {
        if (originPort == null || destinationPort == null || departureDate == null) {
            return List.of();
        }
        return routes.findAll().stream()
                .filter(route -> route.getDeparturePort().getPortCode().equals(originPort)
                        && route.getArrivalPort().getPortCode().equals(destinationPort))
                .flatMap(route -> trips.findByRouteAndDate(route.getRouteCode(), departureDate).stream())
                // Το ίδιο το δρομολόγιο πρέπει να ανήκει σε γραμμή με αυτά τα λιμάνια.
                .filter(trip -> trip.getRoute().getDeparturePort().getPortCode().equals(originPort)
                        && trip.getRoute().getArrivalPort().getPortCode().equals(destinationPort))
                .filter(trip -> trip.getStatus() != TripStatus.CANCELLED)
                .sorted(Comparator.comparing(Trip::getDepartureDateTime))
                .map(Trip::getTripCode)
                .toList();
    }
}
