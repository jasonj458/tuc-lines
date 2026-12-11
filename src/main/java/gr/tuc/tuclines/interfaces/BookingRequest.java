package gr.tuc.tuclines.interfaces;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Αίτημα δημιουργίας κράτησης από το συνδεδεμένο πελάτη.
 *
 * @param tripCode         ο κωδικός του δρομολογίου
 * @param routeCode        ο κωδικός της γραμμής
 * @param departureDate    η ημερομηνία αναχώρησης
 * @param customerUsername το όνομα του πελάτη που κάνει την κράτηση
 * @param passengers       οι επιβάτες, τουλάχιστον ένας
 * @param vehicles         τα οχήματα της κράτησης
 * @param promoCode        ο κωδικός προσφοράς, ή {@code null}
 */
public record BookingRequest(
        String tripCode,
        String routeCode,
        LocalDate departureDate,
        String customerUsername,
        List<PassengerRequest> passengers,
        List<VehicleRequest> vehicles,
        String promoCode) {

    public BookingRequest {
        Objects.requireNonNull(tripCode, "tripCode");
        Objects.requireNonNull(routeCode, "routeCode");
        if (tripCode.isBlank() || routeCode.isBlank()) {
            throw new IllegalArgumentException("blank trip or route code");
        }
        Objects.requireNonNull(departureDate, "departureDate");
        Objects.requireNonNull(customerUsername, "customerUsername");
        if (customerUsername.isBlank()) {
            throw new IllegalArgumentException("blank customer");
        }
        passengers = List.copyOf(Objects.requireNonNull(passengers, "passengers"));
        vehicles = List.copyOf(Objects.requireNonNull(vehicles, "vehicles"));
        if (passengers.isEmpty()) {
            throw new IllegalArgumentException("at least one passenger is required");
        }
    }
}
