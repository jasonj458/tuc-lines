package gr.tuc.tuclines.model.network;

import java.time.LocalDateTime;
import java.util.Objects;

public class Trip {

    private final String tripCode;
    private final LocalDateTime originalDepartureDateTime;
    private LocalDateTime departureDateTime;
    private LocalDateTime arrivalDateTime;
    private LocalDateTime actualDepartureTime;
    private LocalDateTime actualArrivalTime;
    private String cancellationReason;
    private TripStatus status;
    private volatile Route route;
    private final Ship ship;

    public Trip(String tripCode, LocalDateTime originalDepartureDateTime, LocalDateTime departureDateTime,
            LocalDateTime arrivalDateTime, LocalDateTime actualDepartureTime, LocalDateTime actualArrivalTime,
            String cancellationReason, TripStatus status, Route route, Ship ship) {
        this.tripCode = tripCode;
        this.originalDepartureDateTime = originalDepartureDateTime;
        this.departureDateTime = departureDateTime;
        this.arrivalDateTime = arrivalDateTime;
        this.actualDepartureTime = actualDepartureTime;
        this.actualArrivalTime = actualArrivalTime;
        this.cancellationReason = cancellationReason;
        this.status = status;
        this.route = Objects.requireNonNull(route, "route");
        this.ship = Objects.requireNonNull(ship, "ship");
        route.addTrip(this);
    }

    public String getTripCode() {
        return tripCode;
    }

    public LocalDateTime getOriginalDepartureDateTime() {
        return originalDepartureDateTime;
    }

    public LocalDateTime getDepartureDateTime() {
        return departureDateTime;
    }

    public void setDepartureDateTime(LocalDateTime departureDateTime) {
        this.departureDateTime = departureDateTime;
    }

    public LocalDateTime getArrivalDateTime() {
        return arrivalDateTime;
    }

    public void setArrivalDateTime(LocalDateTime arrivalDateTime) {
        this.arrivalDateTime = arrivalDateTime;
    }

    public LocalDateTime getActualDepartureTime() {
        return actualDepartureTime;
    }

    public void setActualDepartureTime(LocalDateTime actualDepartureTime) {
        this.actualDepartureTime = actualDepartureTime;
    }

    public LocalDateTime getActualArrivalTime() {
        return actualArrivalTime;
    }

    public void setActualArrivalTime(LocalDateTime actualArrivalTime) {
        this.actualArrivalTime = actualArrivalTime;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(String cancellationReason) {
        this.cancellationReason = cancellationReason;
    }

    public TripStatus getStatus() {
        return status;
    }

    public void setStatus(TripStatus status) {
        this.status = status;
    }

    public Route getRoute() {
        return route;
    }

    /** Package-private so that Route can keep both sides of the association in sync. Caller holds the association lock. */
    void setRoute(Route route) {
        this.route = route;
    }

    /** Moves this trip to another route atomically, without leaving it detached. */
    public void moveTo(Route newRoute) {
        Objects.requireNonNull(newRoute, "newRoute");
        synchronized (Route.ASSOCIATION_LOCK) {
            if (this.route == newRoute) {
                return;
            }
            if (this.route != null) {
                this.route.detachTrip(this);
            }
            this.route = newRoute;
            newRoute.addTrip(this);
        }
    }

    public Ship getShip() {
        return ship;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Trip trip = (Trip) o;
        return tripCode != null && Objects.equals(tripCode, trip.tripCode);
    }

    @Override
    public int hashCode() {
        return tripCode == null ? System.identityHashCode(this) : Objects.hash(tripCode);
    }
}
