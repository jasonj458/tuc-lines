package gr.tuc.tuclines.interfaces;

import java.util.Objects;

/**
 * Μία κατηγορία θέσεων σε δήλωση πώλησης ή ακύρωσης.
 *
 * @param category η κατηγορία (π.χ. {@code DECK}, {@code CABIN}, {@code VEHICLE})
 * @param quantity το πλήθος
 */
public record SalesItem(String category, int quantity) {

    public SalesItem {
        Objects.requireNonNull(category, "category");
        if (category.isBlank()) {
            throw new IllegalArgumentException("category must not be blank");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Το quantity πρέπει να είναι θετικό: " + quantity);
        }
    }
}
