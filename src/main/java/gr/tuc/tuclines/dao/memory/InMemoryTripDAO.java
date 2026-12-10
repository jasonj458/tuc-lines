package gr.tuc.tuclines.dao.memory;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.network.Trip;

/**
 * In-memory {@link TripDAO}.
 *
 * <p>Το {@link #findByRouteAndDate} επιστρέφει κενή λίστα μέχρι το F2.1 να δώσει
 * στο {@link Trip} τα πεδία γραμμής και αναχώρησης, ώστε να μπορεί να φιλτράρει.</p>
 */
final class InMemoryTripDAO extends InMemoryDAO<Trip> implements TripDAO {

    @Override
    public List<Trip> findByRouteAndDate(String routeCode, LocalDate departureDate) {
        Objects.requireNonNull(routeCode, "routeCode");
        Objects.requireNonNull(departureDate, "departureDate");
        return List.of();
    }
}
