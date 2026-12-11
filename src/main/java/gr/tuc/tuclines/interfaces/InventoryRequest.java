package gr.tuc.tuclines.interfaces;

import java.util.List;
import java.util.Objects;

/**
 * Το σύνολο θέσεων και οχημάτων που ζητά μια κράτηση από ένα δρομολόγιο.
 *
 * @param seats    οι ζητούμενες θέσεις ανά κατηγορία
 * @param vehicles τα ζητούμενα οχήματα
 */
public record InventoryRequest(List<SeatRequest> seats, List<VehicleRequest> vehicles) {

    public InventoryRequest {
        seats = List.copyOf(Objects.requireNonNull(seats, "seats"));
        vehicles = List.copyOf(Objects.requireNonNull(vehicles, "vehicles"));
        if (seats.isEmpty() && vehicles.isEmpty()) {
            throw new IllegalArgumentException("at least one seat or vehicle is required");
        }
    }
}
