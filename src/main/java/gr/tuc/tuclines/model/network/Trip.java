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
    private final Route route;
    private final Ship ship;

    /**
     * Package-private: τα δρομολόγια δημιουργούνται μόνο μέσω {@link Route#scheduleTrip},
     * ώστε η Route να ελέγχει τη μοναδικότητα του κωδικού πριν καταχωρίσει το Trip.
     * Ένα νέο δρομολόγιο ξεκινά {@link TripStatus#SCHEDULED}, με την αρχική ώρα αναχώρησης
     * ίση με την προγραμματισμένη.
     */
    Trip(String tripCode, LocalDateTime departureDateTime, LocalDateTime arrivalDateTime, Route route, Ship ship) {
        this.tripCode = Objects.requireNonNull(tripCode, "tripCode");
        this.originalDepartureDateTime = departureDateTime;
        this.departureDateTime = departureDateTime;
        this.arrivalDateTime = arrivalDateTime;
        this.status = TripStatus.SCHEDULED;
        this.route = Objects.requireNonNull(route, "route");
        this.ship = Objects.requireNonNull(ship, "ship");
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

    public Ship getShip() {
        return ship;
    }

    /**
     * Δύο δρομολόγια είναι ίσα όταν έχουν τον ίδιο {@code tripCode}, ανεξάρτητα από τη γραμμή,
     * επειδή ο κωδικός είναι μοναδικός σε όλο το σύστημα (τον επιβάλλει το {@code TripDAO.save}).
     */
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
