package gr.tuc.tuclines.interfaces;

import java.util.Objects;

import gr.tuc.tuclines.model.network.SeatCategory;

/**
 * Αίτημα για συγκεκριμένο πλήθος θέσεων μιας κατηγορίας.
 *
 * @param category η κατηγορία θέσης
 * @param count    το πλήθος θέσεων, θετικό
 */
public record SeatRequest(SeatCategory category, int count) {

    public SeatRequest {
        Objects.requireNonNull(category, "category");
        if (count <= 0) {
            throw new IllegalArgumentException("count must be positive");
        }
    }
}
