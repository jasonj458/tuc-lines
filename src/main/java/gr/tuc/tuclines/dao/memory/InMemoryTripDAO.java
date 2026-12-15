package gr.tuc.tuclines.dao.memory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.Trip;

/**
 * Αποθήκευση δρομολογίων. Από το F2.1 η αναζήτηση γίνεται απευθείας στα πεδία
 * του {@link Trip}, ώστε να μην υπάρχει ξεχωριστός πίνακας μεταδεδομένων που
 * μπορεί να μείνει εκτός συγχώνευσης με την οντότητα.
 */
public final class InMemoryTripDAO extends InMemoryDAO<Trip> implements TripDAO {

    @Override
    public synchronized void save(String id, Trip trip) {
        Trip previous = findById(id).orElse(null);
        Objects.requireNonNull(trip, "entity");
        super.save(id, trip);
        if (previous != null && previous != trip) {
            detach(previous);
        }
    }

    @Override
    public synchronized void delete(String id) {
        Trip previous = findById(id).orElse(null);
        super.delete(id);
        detach(previous);
    }

    @Override
    public synchronized List<Trip> findByRouteAndDate(String routeCode, LocalDate departureDate) {
        Objects.requireNonNull(routeCode, "routeCode");
        Objects.requireNonNull(departureDate, "departureDate");
        return findAll().stream()
                .filter(trip -> routeCode.equals(routeCodeOf(trip)))
                .filter(trip -> departureDate.equals(departureDateOf(trip)))
                .toList();
    }

    private static void detach(Trip trip) {
        if (trip == null) {
            return;
        }
        Route route = trip.getRoute();
        if (route != null) {
            route.removeTrip(trip);
        }
    }

    private static String routeCodeOf(Trip trip) {
        Route route = trip.getRoute();
        return route == null ? null : route.getRouteCode();
    }

    private static LocalDate departureDateOf(Trip trip) {
        LocalDateTime departureDateTime = trip.getDepartureDateTime();
        return departureDateTime == null ? null : departureDateTime.toLocalDate();
    }
}
