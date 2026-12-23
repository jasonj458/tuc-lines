package gr.tuc.tuclines.service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Objects;

import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

/** Ελέγχει αν το πλοίο έχει ολοκληρώσει τον χρόνο προετοιμασίας από προηγούμενη άφιξη (FR-51, BR-004). */
public final class TripReadiness {
    private TripReadiness() { }

    public static boolean shipIsSailing(Trip trip, Collection<Trip> allTrips) {
        return allTrips.stream().anyMatch(other -> other != trip
                && other.getShip().equals(trip.getShip())
                && !isConcurrentOppositePairing(other, trip)
                && other.getStatus() == TripStatus.DEPARTED);
    }

    public static boolean isReady(Trip trip, Collection<Trip> allTrips, LocalDateTime now) {
        if (shipIsSailing(trip, allTrips)) {
            return false;
        }
        Ship ship = trip.getShip();
        for (Trip other : allTrips) {
            if (other == trip || !other.getShip().equals(ship)
                    || isConcurrentOppositePairing(other, trip)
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

    /**
     * Το πρόγραμμα του παλιού συστήματος (PROGRAMMA.DAT) και ο mock server δίνουν τα δύο αντίθετα
     * σκέλη μιας γραμμής (π.χ. T101 Χανιά→Πειραιάς και T102 Πειραιάς→Χανιά) στο ίδιο πλοίο και στην
     * ίδια ώρα. Τα θεωρούμε δύο αδελφά πλοία της ίδιας γραμμής, ώστε να μη μπλοκάρει το ένα το άλλο·
     * διαδοχικά σκέλη του ίδιου πλοίου ελέγχονται κανονικά.
     */
    static boolean isConcurrentOppositePairing(Trip a, Trip b) {
        return a.getOriginalDepartureDateTime().equals(b.getOriginalDepartureDateTime())
                && Objects.equals(a.getRoute().getDeparturePort().getPortCode(),
                        b.getRoute().getArrivalPort().getPortCode())
                && Objects.equals(a.getRoute().getArrivalPort().getPortCode(),
                        b.getRoute().getDeparturePort().getPortCode());
    }
}
