package gr.tuc.tuclines.model.network;

import gr.tuc.tuclines.util.Require;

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
        requireValidityPeriod(validFrom, validTo);
        this.routeCode = Require.text(routeCode, "routeCode");
        this.departureTime = Require.present(departureTime, "departureTime");
        this.duration = Require.present(duration, "duration");
        this.daysOfWeek = Require.text(daysOfWeek, "daysOfWeek");
        this.validFrom = validFrom;
        this.validTo = validTo;
        this.isActive = Require.present(isActive, "isActive");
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
        this.departureTime = Require.present(departureTime, "departureTime");
    }

    public Duration getDuration() {
        return duration;
    }

    public void setDuration(Duration duration) {
        this.duration = Require.present(duration, "duration");
    }

    public String getDaysOfWeek() {
        return daysOfWeek;
    }

    public void setDaysOfWeek(String daysOfWeek) {
        this.daysOfWeek = Require.text(daysOfWeek, "daysOfWeek");
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    /** @throws IllegalArgumentException αν η νέα αρχή είναι μετά το {@link #getValidTo()} */
    public void setValidFrom(LocalDate validFrom) {
        setValidityPeriod(validFrom, validTo);
    }

    public LocalDate getValidTo() {
        return validTo;
    }

    /** @throws IllegalArgumentException αν το νέο τέλος είναι πριν το {@link #getValidFrom()} */
    public void setValidTo(LocalDate validTo) {
        setValidityPeriod(validFrom, validTo);
    }

    /**
     * Αλλάζει μαζί αρχή και τέλος ισχύος, ώστε να μπορεί το διάστημα να μετακινηθεί
     * χωρίς ενδιάμεση άκυρη κατάσταση.
     *
     * @throws IllegalArgumentException αν {@code validFrom > validTo}
     */
    public void setValidityPeriod(LocalDate validFrom, LocalDate validTo) {
        requireValidityPeriod(validFrom, validTo);
        this.validFrom = validFrom;
        this.validTo = validTo;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = Require.present(isActive, "isActive");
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
     * Δημιουργεί και καταχωρίζει νέο δρομολόγιο αυτής της γραμμής. Είναι ο μόνος τρόπος
     * να δημιουργηθεί {@link Trip}, ώστε οι δύο πλευρές της σχέσης να μένουν πάντα συνεπείς.
     * Το {@code tripCode} είναι μοναδικό σε όλο το σύστημα· εδώ ελέγχεται μόνο μέσα στη γραμμή,
     * και ο έλεγχος σε όλες τις γραμμές γίνεται στο {@code TripDAO.save}.
     *
     * @throws NullPointerException αν λείπει κάποιο υποχρεωτικό όρισμα
     * @throws IllegalArgumentException αν η γραμμή έχει ήδη δρομολόγιο με τον ίδιο κωδικό,
     *         ή αν η άφιξη δεν είναι μετά την αναχώρηση
     */
    public Trip scheduleTrip(String tripCode, LocalDateTime departureDateTime, LocalDateTime arrivalDateTime,
            Ship ship) {
        Require.text(tripCode, "tripCode");
        Require.present(ship, "ship");
        Trip.requireArrivalAfterDeparture(departureDateTime, arrivalDateTime);
        synchronized (ASSOCIATION_LOCK) {
            for (Trip registered : trips) {
                if (tripCode.equals(registered.getTripCode())) {
                    throw new IllegalArgumentException("Trip " + tripCode + " already exists in route " + routeCode + ".");
                }
            }
            Trip trip = new Trip(tripCode, departureDateTime, arrivalDateTime, this, ship);
            trips.add(trip);
            return trip;
        }
    }

    /**
     * Καταχωρίζει ξανά ένα υπάρχον δρομολόγιο στη γραμμή του (π.χ. όταν αποθηκεύεται
     * ξανά στο DAO μετά από διαγραφή). Είναι idempotent για το ίδιο instance.
     *
     * @throws NullPointerException αν {@code trip} είναι {@code null}
     * @throws IllegalArgumentException αν το δρομολόγιο ανήκει σε άλλη γραμμή ή
     *         υπάρχει ήδη άλλο instance με τον ίδιο κωδικό στη γραμμή
     */
    public void attachTrip(Trip trip) {
        Objects.requireNonNull(trip, "trip");
        if (trip.getRoute() != this) {
            throw new IllegalArgumentException(
                    "trip " + trip.getTripCode() + " does not belong to route " + routeCode + ".");
        }
        synchronized (ASSOCIATION_LOCK) {
            for (Trip registered : trips) {
                if (registered == trip) {
                    return;
                }
                if (trip.getTripCode().equals(registered.getTripCode())) {
                    throw new IllegalArgumentException(
                            "Trip " + trip.getTripCode() + " already exists in route " + routeCode + ".");
                }
            }
            trips.add(trip);
        }
    }

    /** Πρότυπο για παραγωγή δρομολογίων από το ωράριο, τη διάρκεια και το πλοίο της γραμμής. */
    public Trip tripPrototype() {
        var departure = getValidFrom().atTime(getDepartureTime());
        return new Trip(getRouteCode(), departure, departure.plus(getDuration()), this, getDefaultShip());
    }

    /**
     * Αφαιρεί το συγκεκριμένο instance από τη γραμμή (π.χ. όταν διαγράφεται από το DAO).
     * Το {@link Trip#getRoute()} δεν αλλάζει: το Trip ανήκει πάντα στη γραμμή που το δημιούργησε.
     */
    public void removeTrip(Trip trip) {
        if (trip == null) {
            return;
        }
        synchronized (ASSOCIATION_LOCK) {
            trips.removeIf(registered -> registered == trip);
        }
    }

    public List<RouteTariff> getRouteTariffs() {
        synchronized (CompositionOwnership.LOCK) {
            return List.copyOf(routeTariffs);
        }
    }

    public void addRouteTariff(RouteTariff routeTariff) {
        Objects.requireNonNull(routeTariff, "routeTariff");
        TariffCategoryType categoryType = routeTariff.getCategoryType();
        String categoryName = routeTariff.getCategoryName();
        Season season = routeTariff.getSeason();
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

    public RouteTariff putRouteTariff(RouteTariff tariff) {
        synchronized (CompositionOwnership.LOCK) {
            if (tariff.getOwner() != null && tariff.getOwner() != this) {
                throw new IllegalStateException("tariff already belongs to another route");
            }
            for (int i = 0; i < routeTariffs.size(); i++) {
                RouteTariff previous = routeTariffs.get(i);
                if (previous.getCategoryType() == tariff.getCategoryType()
                        && previous.getCategoryName().equals(tariff.getCategoryName())
                        && previous.getSeason() == tariff.getSeason()) {
                    previous.setOwner(null);
                    tariff.setOwner(this);
                    routeTariffs.set(i, tariff);
                    return previous;
                }
            }
            addRouteTariff(tariff);
            return null;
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
        return routeCode.equals(route.routeCode);
    }

    @Override
    public int hashCode() {
        return routeCode.hashCode();
    }

    /** Διάστημα ισχύος: {@code validFrom ≤ validTo}. */
    private static void requireValidityPeriod(LocalDate validFrom, LocalDate validTo) {
        Require.present(validFrom, "validFrom");
        Require.present(validTo, "validTo");
        if (validFrom.isAfter(validTo)) {
            throw new IllegalArgumentException("validFrom " + validFrom + " is after validTo " + validTo);
        }
    }
}
