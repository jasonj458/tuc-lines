package gr.tuc.tuclines.interfaces;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Είσοδος τιμολόγησης: δρομολόγιο, ημερομηνία αναχώρησης, επιβάτες, οχήματα και προσφορά.
 *
 * @param tripCode      ο κωδικός του δρομολογίου
 * @param routeCode     ο κωδικός της γραμμής
 * @param departureDate η ημερομηνία αναχώρησης, για τον καθορισμό εποχής
 * @param passengers    οι επιβάτες προς τιμολόγηση
 * @param vehicles      τα οχήματα προς τιμολόγηση
 * @param promoCode     ο κωδικός προσφοράς, ή {@code null}
 */
public record PricingRequest(
        String tripCode,
        String routeCode,
        LocalDate departureDate,
        List<PassengerRequest> passengers,
        List<VehicleRequest> vehicles,
        String promoCode) {

    public PricingRequest {
        Objects.requireNonNull(tripCode, "tripCode");
        Objects.requireNonNull(routeCode, "routeCode");
        if (tripCode.isBlank() || routeCode.isBlank()) {
            throw new IllegalArgumentException("blank trip or route code");
        }
        Objects.requireNonNull(departureDate, "departureDate");
        passengers = List.copyOf(Objects.requireNonNull(passengers, "passengers"));
        vehicles = List.copyOf(Objects.requireNonNull(vehicles, "vehicles"));
        if (passengers.isEmpty()) {
            throw new IllegalArgumentException("at least one passenger is required");
        }
    }
}
