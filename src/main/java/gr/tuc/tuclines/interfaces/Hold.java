package gr.tuc.tuclines.interfaces;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Προσωρινή δέσμευση θέσεων και οχημάτων για ένα δρομολόγιο.
 *
 * @param holdId    το αναγνωριστικό της δέσμευσης
 * @param tripCode  ο κωδικός του δρομολογίου
 * @param createdAt η ώρα δημιουργίας
 * @param expiresAt η ώρα λήξης, ίση ή μεταγενέστερη του {@code createdAt}
 */
public record Hold(String holdId, String tripCode, LocalDateTime createdAt, LocalDateTime expiresAt) {

    public Hold {
        Objects.requireNonNull(holdId, "holdId");
        Objects.requireNonNull(tripCode, "tripCode");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (expiresAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("expiresAt must not precede createdAt");
        }
    }
}
