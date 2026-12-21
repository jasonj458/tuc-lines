package gr.tuc.tuclines.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.RouteDAO;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.Trip;

/**
 * Δημιουργεί τα δρομολόγια (Trip) μιας περιόδου από τις γραμμές-πρότυπα.
 *
 * <p>Για κάθε ενεργή γραμμή και κάθε ημέρα της περιόδου που η γραμμή ισχύει
 * ({@code validFrom}–{@code validTo}) και εκτελείται ({@code daysOfWeek}, π.χ. {@code "MON,WED"}),
 * δημιουργεί ένα δρομολόγιο με κωδικό {@code <γραμμή>-<ΕΕΕΕΜΜΗΗ>}, π.χ. {@code T101-20270706}.
 * Είναι ο ίδιος κωδικός με το sailingId της υπηρεσίας πρακτορείων, οπότε τα αιτήματα
 * βρίσκουν το δρομολόγιό τους με ένα {@code TripDAO.findById}.</p>
 *
 * <p>Δρομολόγιο που υπάρχει ήδη δεν αλλάζει, οπότε η κλήση μπορεί να γίνει ξανά για
 * επικαλυπτόμενη περίοδο.</p>
 */
public final class TimetableGenerator {

    private final RouteDAO routes;
    private final TripDAO trips;

    public TimetableGenerator(RouteDAO routes, TripDAO trips) {
        this.routes = Objects.requireNonNull(routes, "routes");
        this.trips = Objects.requireNonNull(trips, "trips");
    }

    /**
     * @param from πρώτη ημέρα (περιλαμβάνεται)
     * @param to   τελευταία ημέρα (περιλαμβάνεται)
     * @return πόσα νέα δρομολόγια δημιουργήθηκαν
     */
    public synchronized int createTrips(LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("to before from");
        }
        int created = 0;
        for (Route route : routes.findAll()) {
            if (!route.getIsActive()) {
                continue;
            }
            List<String> days = Arrays.stream(route.getDaysOfWeek().split(","))
                    .map(day -> day.strip().toUpperCase(Locale.ROOT))
                    .toList();
            Trip prototype = null;
            for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
                if (runsOn(route, days, date)) {
                    if (prototype == null) {
                        prototype = route.tripPrototype();
                    }
                    created += createTrip(route, prototype, date) ? 1 : 0;
                }
            }
        }
        return created;
    }

    /** Ημέρα μέσα στην περίοδο ισχύος της γραμμής και στις ημέρες εκτέλεσής της. */
    private static boolean runsOn(Route route, List<String> days, LocalDate date) {
        return !date.isBefore(route.getValidFrom()) && !date.isAfter(route.getValidTo())
                && days.contains(shortName(date.getDayOfWeek()));
    }

    private boolean createTrip(Route route, Trip prototype, LocalDate date) {
        String code = route.getRouteCode() + "-" + date.format(DateTimeFormatter.BASIC_ISO_DATE);
        if (trips.findById(code).isPresent()) {
            return false;
        }
        Trip trip = prototype.copyFor(date);
        try {
            trips.save(code, trip);
        } catch (RuntimeException | Error failure) {
            route.removeTrip(trip);
            throw failure;
        }
        return true;
    }

    /** {@code MONDAY} → {@code MON}, η μορφή του {@code Route.daysOfWeek}. */
    private static String shortName(DayOfWeek day) {
        return day.name().substring(0, 3);
    }
}
