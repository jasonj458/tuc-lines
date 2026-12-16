package gr.tuc.tuclines.model.network;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Έλεγχοι για τα υποχρεωτικά πεδία (πολλαπλότητα [1]) του Σχ. 8.1
 * ({@code docs/uml/domain-model/network-fleet-and-pricing.puml}).
 * Τα πεδία με [0..1] δεν περνούν από εδώ.
 */
final class Require {

    private Require() {
    }

    /** Υποχρεωτικό πεδίο: δεν επιτρέπεται {@code null}. */
    static <T> T present(T value, String field) {
        return Objects.requireNonNull(value, field + " is required");
    }

    /** Υποχρεωτικό κείμενο (π.χ. κωδικός): ούτε {@code null} ούτε κενό. */
    static String text(String value, String field) {
        present(value, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }

    /** Διάστημα ισχύος: {@code validFrom ≤ validTo}. */
    static void validityPeriod(LocalDate validFrom, LocalDate validTo) {
        present(validFrom, "validFrom");
        present(validTo, "validTo");
        if (validFrom.isAfter(validTo)) {
            throw new IllegalArgumentException("validFrom " + validFrom + " is after validTo " + validTo);
        }
    }

    /** Δρομολόγιο: η άφιξη είναι αυστηρά μετά την αναχώρηση. */
    static void arrivalAfterDeparture(LocalDateTime departure, LocalDateTime arrival) {
        present(departure, "departureDateTime");
        present(arrival, "arrivalDateTime");
        if (!arrival.isAfter(departure)) {
            throw new IllegalArgumentException("arrivalDateTime " + arrival
                    + " must be after departureDateTime " + departure);
        }
    }
}
