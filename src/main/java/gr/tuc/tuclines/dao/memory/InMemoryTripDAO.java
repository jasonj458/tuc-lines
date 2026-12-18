package gr.tuc.tuclines.dao.memory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.Trip;

/**
 * Αποθήκευση δρομολογίων. Το {@code tripCode} είναι μοναδικό σε όλο το σύστημα και είναι
 * το κλειδί της αποθήκης: το {@link #save} δέχεται μόνο {@code id} ίσο με τον κωδικό του
 * Trip και απορρίπτει άλλο Trip με κωδικό που υπάρχει ήδη (π.χ. από άλλη γραμμή).
 * Από το F2.1 η αναζήτηση γίνεται απευθείας στα πεδία
 * του {@link Trip}, ώστε να μην υπάρχει ξεχωριστός πίνακας μεταδεδομένων που
 * μπορεί να μείνει εκτός συγχώνευσης με την οντότητα.
 */
public final class InMemoryTripDAO extends InMemoryDAO<Trip> implements TripDAO {

    /**
     * {@inheritDoc}
     *
     * @throws IllegalArgumentException αν το {@code id} διαφέρει από το {@code trip.getTripCode()}
     * @throws IllegalStateException αν υπάρχει ήδη άλλο Trip με τον ίδιο κωδικό
     */
    @Override
    public synchronized void save(String id, Trip trip) {
        Objects.requireNonNull(trip, "entity");
        if (!trip.getTripCode().equals(id)) {
            throw new IllegalArgumentException(
                    "DAO key " + id + " does not match trip code " + trip.getTripCode() + ".");
        }
        Trip existing = findById(id).orElse(null);
        if (existing != null && existing != trip) {
            throw new IllegalStateException("Trip " + id + " already exists in route "
                    + routeCodeOf(existing) + "; trip codes are unique across all routes.");
        }
        super.save(id, trip);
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
