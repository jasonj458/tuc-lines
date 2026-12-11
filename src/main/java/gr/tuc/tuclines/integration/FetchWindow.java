package gr.tuc.tuclines.integration;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Το χρονικό παράθυρο (from, to] μιας λήψης από τις mock υπηρεσίες.
 *
 * <p>Κανόνες του οδηγού υπηρεσιών: η λήψη ζητά από την τελευταία <b>επιτυχή</b> λήψη
 * ως τώρα, το πολύ 336 ώρες (14 ημέρες) πίσω. Αν μια λήψη αποτύχει, το {@code from}
 * δεν προχωρά και το ίδιο διάστημα ξαναζητείται στο επόμενο βήμα.</p>
 */
public record FetchWindow(LocalDateTime from, LocalDateTime to) {

    /** Μέγιστο μήκος παραθύρου που δέχεται ο server. */
    public static final Duration MAX_SPAN = Duration.ofHours(336);

    public FetchWindow {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (!to.isAfter(from)) {
            throw new IllegalArgumentException("Το to πρέπει να είναι μετά το from: " + from + " / " + to);
        }
        if (Duration.between(from, to).compareTo(MAX_SPAN) > 0) {
            throw new IllegalArgumentException("Παράθυρο πάνω από 336 ώρες: " + from + " / " + to);
        }
    }

    /**
     * Παράθυρο από την τελευταία επιτυχή λήψη ως τώρα, κομμένο στις 336 ώρες.
     *
     * @param lastSuccess η τελευταία επιτυχής λήψη, ή {@code null} αν δεν έγινε ακόμα
     * @param now         η ώρα του ρολογιού της προσομοίωσης
     */
    public static FetchWindow since(LocalDateTime lastSuccess, LocalDateTime now) {
        LocalDateTime earliest = now.minus(MAX_SPAN);
        LocalDateTime from = lastSuccess == null || lastSuccess.isBefore(earliest) ? earliest : lastSuccess;
        return new FetchWindow(from, now);
    }

    /** {@code true} αν η χρονική στιγμή ανήκει στο (from, to]. */
    public boolean contains(LocalDateTime t) {
        return t.isAfter(from) && !t.isAfter(to);
    }
}
