package gr.tuc.tuclines.dao.memory;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.network.Trip;

/**
 * Αποθήκευση δρομολογίων. Μέχρι το F2.1 τα στοιχεία αναζήτησης δίνονται
 * από το fixture κατά το save, επειδή το Trip δεν έχει ακόμη πεδία.
 */
public final class InMemoryTripDAO extends InMemoryDAO<Trip> implements TripDAO {

    private record Departure(String route, LocalDate date) {}
    private final Map<String, Departure> departures = new LinkedHashMap<>();

    /** Αποθηκεύει δρομολόγιο μαζί με τη γραμμή και την ημερομηνία αναχώρησης. */
    public synchronized void save(String id, Trip trip, String routeCode, LocalDate date) {
        Objects.requireNonNull(routeCode, "routeCode");
        Objects.requireNonNull(date, "date");
        if (routeCode.isBlank()) {
            throw new IllegalArgumentException("Empty route code");
        }
        super.save(id, trip);
        departures.put(id, new Departure(routeCode, date));
    }

    /**
     * Ενημέρωση μέσω {@link TripDAO}: κρατά τη γραμμή και την ημερομηνία που υπάρχουν ήδη.
     * Νέο δρομολόγιο χωρίς στοιχεία αναχώρησης βρίσκεται μόνο μέσω ID και findAll.
     */
    @Override
    public synchronized void save(String id, Trip trip) {
        super.save(id, trip);
    }

    @Override
    public synchronized void delete(String id) {
        super.delete(id);
        departures.remove(id);
    }

    @Override
    public synchronized List<Trip> findByRouteAndDate(String routeCode, LocalDate departureDate) {
        Departure key = new Departure(Objects.requireNonNull(routeCode), Objects.requireNonNull(departureDate));
        return departures.entrySet().stream()
                .filter(entry -> entry.getValue().equals(key))
                .map(entry -> findById(entry.getKey()).orElseThrow())
                .toList();
    }
}
