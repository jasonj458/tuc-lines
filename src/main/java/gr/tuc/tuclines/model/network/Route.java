package gr.tuc.tuclines.model.network;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Route {

    /** Shared by Route and Trip so every association mutation is atomic. */
    static final Object ASSOCIATION_LOCK = new Object();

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

    public void addTrip(Trip trip) {
        Objects.requireNonNull(trip, "trip");
        synchronized (ASSOCIATION_LOCK) {
            if (trip.getRoute() != null && trip.getRoute() != this) {
                throw new IllegalArgumentException("trip belongs to a different route");
            }
            for (int i = 0; i < trips.size(); i++) {
                Trip registered = trips.get(i);
                if (registered == trip) {
                    return;
                }
                if (registered.equals(trip)) {
                    registered.setRoute(null);
                    trips.set(i, trip);
                    trip.setRoute(this);
                    return;
                }
            }
            trip.setRoute(this);
            trips.add(trip);
        }
    }

    /** Removes the exact trip instance from this route without clearing its route link, for atomic moves. */
    void detachTrip(Trip trip) {
        synchronized (ASSOCIATION_LOCK) {
            for (int i = 0; i < trips.size(); i++) {
                if (trips.get(i) == trip) {
                    trips.remove(i);
                    return;
                }
            }
        }
    }

    public void removeTrip(Trip trip) {
        if (trip == null) {
            return;
        }
        synchronized (ASSOCIATION_LOCK) {
            for (int i = 0; i < trips.size(); i++) {
                if (trips.get(i) == trip) {
                    trips.remove(i);
                    trip.setRoute(null);
                    return;
                }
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
