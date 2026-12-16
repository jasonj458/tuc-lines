package gr.tuc.tuclines.model.network;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Route {

    /** Guards the trips list of every Route. */
    private static final Object ASSOCIATION_LOCK = new Object();

    private final String routeCode;
    private LocalTime departureTime;
    private Duration duration;
    private String daysOfWeek;
    private LocalDate validFrom;
    private LocalDate validTo;
    private Boolean isActive;
    private final Port departurePort;
    private final Port arrivalPort;
    private final Ship defaultShip;
    private final List<Trip> trips = new ArrayList<>();
    private final List<RouteTariff> routeTariffs = new ArrayList<>();

    public Route(String routeCode, LocalTime departureTime, Duration duration, String daysOfWeek,
            LocalDate validFrom, LocalDate validTo, Boolean isActive, Port departurePort, Port arrivalPort,
            Ship defaultShip) {
        this.routeCode = routeCode;
        this.departureTime = departureTime;
        this.duration = duration;
        this.daysOfWeek = daysOfWeek;
        this.validFrom = validFrom;
        this.validTo = validTo;
        this.isActive = isActive;
        this.departurePort = Objects.requireNonNull(departurePort, "departurePort");
        this.arrivalPort = Objects.requireNonNull(arrivalPort, "arrivalPort");
        this.defaultShip = Objects.requireNonNull(defaultShip, "defaultShip");
    }

    public String getRouteCode() {
        return routeCode;
    }

    public LocalTime getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(LocalTime departureTime) {
        this.departureTime = departureTime;
    }

    public Duration getDuration() {
        return duration;
    }

    public void setDuration(Duration duration) {
        this.duration = duration;
    }

    public String getDaysOfWeek() {
        return daysOfWeek;
    }

    public void setDaysOfWeek(String daysOfWeek) {
        this.daysOfWeek = daysOfWeek;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public void setValidFrom(LocalDate validFrom) {
        this.validFrom = validFrom;
    }

    public LocalDate getValidTo() {
        return validTo;
    }

    public void setValidTo(LocalDate validTo) {
        this.validTo = validTo;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public Port getDeparturePort() {
        return departurePort;
    }

    public Port getArrivalPort() {
        return arrivalPort;
    }

    public Ship getDefaultShip() {
        return defaultShip;
    }

    public List<Trip> getTrips() {
        synchronized (ASSOCIATION_LOCK) {
            return List.copyOf(trips);
        }
    }

    /**
     * Δημιουργεί νέο δρομολόγιο αυτής της γραμμής, σε κατάσταση {@link TripStatus#SCHEDULED}.
     * Είναι ο μόνος τρόπος να δημιουργηθεί {@link Trip}.
     *
     * <p><b>Κύκλος ζωής (μία πηγή αλήθειας):</b> το δρομολόγιο που επιστρέφεται <em>δεν</em>
     * μπαίνει ακόμη στο {@link #getTrips()}. Υπάρχει για το σύστημα μόνο όταν αποθηκευτεί με
     * {@code TripDAO.save}, που το καταχωρίζει στη γραμμή, και παύει να υπάρχει με
     * {@code TripDAO.delete}, που το αφαιρεί. Έτσι το {@link #getTrips()} δείχνει πάντα ακριβώς
     * τα αποθηκευμένα δρομολόγια της γραμμής, όπως και το {@code TripDAO.findByRouteAndDate}.
     * Η ακύρωση δρομολογίου γίνεται με {@link TripStatus#CANCELLED}, όχι με διαγραφή.
     *
     * @throws IllegalArgumentException αν η γραμμή έχει ήδη αποθηκευμένο δρομολόγιο με τον ίδιο κωδικό
     */
    public Trip scheduleTrip(String tripCode, LocalDateTime departureDateTime, LocalDateTime arrivalDateTime,
            Ship ship) {
        Objects.requireNonNull(tripCode, "tripCode");
        Objects.requireNonNull(ship, "ship");
        synchronized (ASSOCIATION_LOCK) {
            requireFreeTripCode(tripCode, null);
            return new Trip(tripCode, departureDateTime, arrivalDateTime, this, ship);
        }
    }

    /**
     * Καταχωρίζει στη γραμμή ένα δρομολόγιο που μόλις αποθηκεύτηκε. Το καλούν μόνο οι
     * υλοποιήσεις του {@code TripDAO} (βλ. {@link #scheduleTrip}). Αν το ίδιο instance είναι ήδη
     * καταχωρισμένο, δεν κάνει τίποτα.
     *
     * @throws IllegalArgumentException αν το δρομολόγιο ανήκει σε άλλη γραμμή ή αν η γραμμή έχει
     *         ήδη άλλο δρομολόγιο με τον ίδιο κωδικό
     */
    public void attachTrip(Trip trip) {
        Objects.requireNonNull(trip, "trip");
        if (trip.getRoute() != this) {
            throw new IllegalArgumentException("Trip " + trip.getTripCode() + " belongs to another route.");
        }
        synchronized (ASSOCIATION_LOCK) {
            for (Trip registered : trips) {
                if (registered == trip) {
                    return;
                }
            }
            requireFreeTripCode(trip.getTripCode(), trip);
            trips.add(trip);
        }
    }

    /**
     * Αφαιρεί το συγκεκριμένο instance από τη γραμμή. Το καλούν μόνο οι υλοποιήσεις του
     * {@code TripDAO} όταν διαγράφεται ή αντικαθίσταται το δρομολόγιο (βλ. {@link #scheduleTrip}).
     * Το {@link Trip#getRoute()} δεν αλλάζει: το Trip ανήκει πάντα στη γραμμή που το δημιούργησε,
     * και αν ξανααποθηκευτεί επιστρέφει σε αυτήν.
     */
    public void removeTrip(Trip trip) {
        if (trip == null) {
            return;
        }
        synchronized (ASSOCIATION_LOCK) {
            trips.removeIf(registered -> registered == trip);
        }
    }

    private void requireFreeTripCode(String tripCode, Trip except) {
        for (Trip registered : trips) {
            if (registered != except && tripCode.equals(registered.getTripCode())) {
                throw new IllegalArgumentException("Trip " + tripCode + " already exists in route " + routeCode + ".");
            }
        }
    }

    public List<RouteTariff> getRouteTariffs() {
        synchronized (CompositionOwnership.LOCK) {
            return List.copyOf(routeTariffs);
        }
    }

    public void addRouteTariff(RouteTariff routeTariff) {
        Objects.requireNonNull(routeTariff, "routeTariff");
        TariffCategoryType categoryType = Objects.requireNonNull(routeTariff.getCategoryType(), "categoryType");
        String categoryName = Objects.requireNonNull(routeTariff.getCategoryName(), "categoryName");
        Season season = Objects.requireNonNull(routeTariff.getSeason(), "season");
        synchronized (CompositionOwnership.LOCK) {
            Route owner = routeTariff.getOwner();
            if (owner != null && owner != this) {
                throw new IllegalStateException("tariff already belongs to another route");
            }
            for (RouteTariff existing : routeTariffs) {
                if (existing == routeTariff) {
                    return;
                }
                if (existing.getCategoryType() == categoryType
                        && categoryName.equals(existing.getCategoryName())
                        && existing.getSeason() == season) {
                    throw new IllegalArgumentException("tariff already defined for "
                            + categoryType + "/" + categoryName + "/" + season);
                }
            }
            routeTariff.setOwner(this);
            routeTariffs.add(routeTariff);
        }
    }

    public void removeRouteTariff(RouteTariff routeTariff) {
        if (routeTariff == null) {
            return;
        }
        synchronized (CompositionOwnership.LOCK) {
            if (routeTariff.getOwner() != this || !routeTariffs.contains(routeTariff)) {
                return;
            }
            if (routeTariffs.size() == 1) {
                throw new IllegalStateException("route must keep at least one tariff");
            }
            routeTariffs.remove(routeTariff);
            routeTariff.setOwner(null);
        }
    }

    /**
     * Checks the {@code 1..*} multiplicity of Fig. 8.1: a route must have at least one
     * {@link RouteTariff}.
     *
     * <p>A route is built step by step (constructor, then {@code addRouteTariff}), so it
     * may be incomplete while it is being assembled. This method is the single place that
     * decides whether it is complete; every {@code RouteDAO} implementation calls it
     * before storing the route. {@link #removeRouteTariff} keeps a complete route complete.
     *
     * @throws IllegalStateException if the route has no tariff
     */
    public void validate() {
        synchronized (CompositionOwnership.LOCK) {
            if (routeTariffs.isEmpty()) {
                throw new IllegalStateException("route " + routeCode + " must define at least one tariff");
            }
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Route route = (Route) o;
        return routeCode != null && Objects.equals(routeCode, route.routeCode);
    }

    @Override
    public int hashCode() {
        return routeCode == null ? System.identityHashCode(this) : Objects.hash(routeCode);
    }
}
