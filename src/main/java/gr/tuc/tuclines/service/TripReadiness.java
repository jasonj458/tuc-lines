package gr.tuc.tuclines.service;

import java.time.LocalDateTime;
import java.util.Collection;

import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

/** Ελέγχει αν το πλοίο έχει ολοκληρώσει τον χρόνο προετοιμασίας από προηγούμενη άφιξη (FR-51, BR-004). */
public final class TripReadiness {
    private TripReadiness() { }

    public static boolean shipIsSailing(Trip trip, Collection<Trip> allTrips) {
        return allTrips.stream().anyMatch(other -> other != trip
                && other.getShip().equals(trip.getShip())
                && other.getStatus() == TripStatus.DEPARTED);
    }

    public static boolean isReady(Trip trip, Collection<Trip> allTrips, LocalDateTime now) {
        if (shipIsSailing(trip, allTrips)) {
            return false;
        }
        Ship ship = trip.getShip();
        for (Trip other : allTrips) {
            if (other == trip || !other.getShip().equals(ship)
                    || other.getStatus() != TripStatus.COMPLETED) {
                continue;
            }
            LocalDateTime arrived = other.getActualArrivalTime() != null
                    ? other.getActualArrivalTime() : other.getArrivalDateTime();
            if (!arrived.isAfter(now) && arrived.plus(ship.getGettingReadyTime()).isAfter(now)) {
                return false;
            }
        }
        return true;
    }
}
