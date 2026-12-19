package gr.tuc.tuclines.policy;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Η απόφαση μιας {@link WeatherPolicy} για ένα δρομολόγιο.
 *
 * @param action       τι πρέπει να γίνει
 * @param newDeparture η νέα ώρα αναχώρησης, μόνο για {@link Action#DELAY}
 * @param reason       το κείμενο για ειδοποίηση ή αιτία ακύρωσης
 */
public record WeatherDecision(Action action, LocalDateTime newDeparture, String reason) {

    /** Οι δυνατές ενέργειες, όπως στο Trip.puml. */
    public enum Action {
        NONE,       // κανονική εκτέλεση
        WARN,       // προειδοποίηση επιβατών, χωρίς αλλαγή κατάστασης
        DELAY,      // καθυστέρηση ως τη λήξη της απαγόρευσης
        RESTORE,    // η απαγόρευση αναθεωρήθηκε: επιστροφή στην αρχική ώρα
        CANCEL      // ακύρωση
    }

    public WeatherDecision {
        Objects.requireNonNull(action, "action");
        if (action == Action.DELAY && newDeparture == null) {
            throw new IllegalArgumentException("a delay needs the new departure");
        }
        if ((action == Action.WARN || action == Action.CANCEL) && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException(action + " needs a reason");     // είναι το κείμενο του μηνύματος
        }
    }

    public static WeatherDecision none() {
        return new WeatherDecision(Action.NONE, null, null);
    }

    public static WeatherDecision warn(String reason) {
        return new WeatherDecision(Action.WARN, null, reason);
    }

    public static WeatherDecision delay(LocalDateTime newDeparture, String reason) {
        return new WeatherDecision(Action.DELAY, newDeparture, reason);
    }

    public static WeatherDecision restore(String reason) {
        return new WeatherDecision(Action.RESTORE, null, reason);
    }

    public static WeatherDecision cancel(String reason) {
        return new WeatherDecision(Action.CANCEL, null, reason);
    }
}
