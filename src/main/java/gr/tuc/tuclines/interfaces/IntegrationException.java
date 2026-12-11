package gr.tuc.tuclines.interfaces;

/**
 * Αποτυχία κλήσης εξωτερικής υπηρεσίας (καιρός, πρακτορεία, σενάρια).
 *
 * <p>Η εξαίρεση κρύβει το {@code MockServerException} του jar: τα υπόλοιπα πακέτα
 * βλέπουν μόνο αυτό το συμβόλαιο. Το {@link #isTransient()} λέει στην υπηρεσία αν
 * η κλήση αξίζει επανάληψη (timeout, 5xx, κομμένο payload) ή αν είναι μόνιμη
 * αποτυχία (π.χ. 422).</p>
 */
public class IntegrationException extends Exception {

    private static final long serialVersionUID = 1L;

    private final boolean transientFailure;

    /**
     * @param message   περιγραφή της αποτυχίας
     * @param transientFailure {@code true} αν η κλήση μπορεί να επαναληφθεί
     */
    public IntegrationException(String message, boolean transientFailure) {
        super(message);
        this.transientFailure = transientFailure;
    }

    /**
     * @param message   περιγραφή της αποτυχίας
     * @param transientFailure {@code true} αν η κλήση μπορεί να επαναληφθεί
     * @param cause     η αρχική αιτία (π.χ. {@code MockServerException})
     */
    public IntegrationException(String message, boolean transientFailure, Throwable cause) {
        super(message, cause);
        this.transientFailure = transientFailure;
    }

    /** {@code true} όταν η αποτυχία είναι προσωρινή και η κλήση μπορεί να επαναληφθεί. */
    public boolean isTransient() {
        return transientFailure;
    }
}
