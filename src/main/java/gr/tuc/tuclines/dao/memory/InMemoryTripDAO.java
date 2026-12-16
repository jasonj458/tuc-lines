package gr.tuc.tuclines.dao.memory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.Trip;

/**
 * Αποθήκευση δρομολογίων. Το DAO είναι η πηγή αλήθειας: το {@link Route#getTrips()} κρατά
 * ακριβώς τα αποθηκευμένα δρομολόγια κάθε γραμμής, γιατί το {@code save} τα καταχωρίζει και
 * το {@code delete} τα αφαιρεί (βλ. {@link Route#scheduleTrip}). Από το F2.1 η αναζήτηση γίνεται απευθείας στα πεδία
 * του {@link Trip}, ώστε να μην υπάρχει ξεχωριστός πίνακας μεταδεδομένων που
 * μπορεί να μείνει εκτός συγχώνευσης με την οντότητα.
 */
public final class InMemoryTripDAO extends InMemoryDAO<Trip> implements TripDAO {

    /**
     * Αποθηκεύει το δρομολόγιο και το καταχωρίζει στη γραμμή του. Αν αντικαθιστά άλλο instance,
     * εκείνο αφαιρείται από τη δική του γραμμή. Αν η καταχώριση απορριφθεί (ίδιος κωδικός με άλλο
     * δρομολόγιο της γραμμής), δεν αλλάζει τίποτα.
     */
    @Override
    public synchronized void save(String id, Trip trip) {
        Trip previous = findById(id).orElse(null);
        Objects.requireNonNull(trip, "entity");
        boolean replacing = previous != null && previous != trip;
        if (replacing) {
            detachIfUnreferenced(previous, id);
        }
        try {
            trip.getRoute().attachTrip(trip);
        } catch (RuntimeException rejected) {
            if (replacing) {
                previous.getRoute().attachTrip(previous);
            }
            throw rejected;
        }
        super.save(id, trip);
    }

    /** Διαγράφει το δρομολόγιο και το αφαιρεί από τη γραμμή του. */
    @Override
    public synchronized void delete(String id) {
        Trip previous = findById(id).orElse(null);
        super.delete(id);
        if (previous != null) {
            detachIfUnreferenced(previous, id);
        }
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

    /** Αφαιρεί το δρομολόγιο από τη γραμμή, εκτός αν είναι αποθηκευμένο και με άλλο κλειδί. */
    private void detachIfUnreferenced(Trip trip, String leavingId) {
        boolean storedElsewhere = findAllEntries().stream()
                .anyMatch(entry -> entry.getValue() == trip && !entry.getKey().equals(leavingId));
        if (!storedElsewhere) {
            trip.getRoute().removeTrip(trip);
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
