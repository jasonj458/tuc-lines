package gr.tuc.tuclines.util;

import java.util.Objects;

/**
 * Έλεγχοι για υποχρεωτικά ορίσματα και πεδία (π.χ. πολλαπλότητα [1] στα διαγράμματα κλάσεων).
 * Τα προαιρετικά πεδία ([0..1]) δεν περνούν από εδώ.
 */
public final class Require {

    private Require() {
    }

    /**
     * Υποχρεωτική τιμή: δεν επιτρέπεται {@code null}.
     *
     * @param <T>   ο τύπος της τιμής
     * @param value η τιμή
     * @param field το όνομα του πεδίου, για το μήνυμα σφάλματος
     * @return η ίδια τιμή
     * @throws NullPointerException αν η τιμή είναι {@code null}
     */
    public static <T> T present(T value, String field) {
        return Objects.requireNonNull(value, field + " is required");
    }

    /**
     * Υποχρεωτικό κείμενο (π.χ. κωδικός): ούτε {@code null} ούτε κενό.
     *
     * @param value το κείμενο
     * @param field το όνομα του πεδίου, για το μήνυμα σφάλματος
     * @return το ίδιο κείμενο
     * @throws NullPointerException     αν το κείμενο είναι {@code null}
     * @throws IllegalArgumentException αν το κείμενο είναι κενό
     */
    public static String text(String value, String field) {
        present(value, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }
}
