package gr.tuc.tuclines.interfaces;

import java.util.Map;
import java.util.Objects;

import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;

/**
 * Διαθέσιμες θέσεις και θέσεις γκαράζ ενός δρομολογίου.
 *
 * @param tripCode  ο κωδικός του δρομολογίου
 * @param seats     οι ελεύθερες θέσεις ανά κατηγορία
 * @param vehicles  οι ελεύθερες θέσεις γκαράζ ανά κατηγορία
 * @param salesOpen {@code true} όταν οι πωλήσεις είναι ακόμα ανοιχτές
 */
public record Availability(
        String tripCode,
        Map<SeatCategory, Integer> seats,
        Map<VehicleCategory, Integer> vehicles,
        boolean salesOpen) {

    public Availability {
        Objects.requireNonNull(tripCode, "tripCode");
        seats = Map.copyOf(Objects.requireNonNull(seats, "seats"));
        vehicles = Map.copyOf(Objects.requireNonNull(vehicles, "vehicles"));
    }

    /** Διαθέσιμες θέσεις για κατηγορία, 0 όταν δεν αναφέρεται. */
    public int seats(SeatCategory category) {
        return seats.getOrDefault(category, 0);
    }

    /** Διαθέσιμες θέσεις γκαράζ για κατηγορία, 0 όταν δεν αναφέρεται. */
    public int vehicles(VehicleCategory category) {
        return vehicles.getOrDefault(category, 0);
    }
}
