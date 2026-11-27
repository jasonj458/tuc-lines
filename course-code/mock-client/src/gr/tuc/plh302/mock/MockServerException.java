package gr.tuc.plh302.mock;

/**
 * Αποτυχία μιας κλήσης στον mock server: δεν απάντησε (status = -1, π.χ. timeout ή διακοπή
 * σύνδεσης) ή απάντησε με κωδικό HTTP εκτός 2xx (π.χ. 503, 500, 422).
 * <p>
 * Ο client δεν ξαναδοκιμάζει ποτέ: οι επαναλήψεις είναι ευθύνη του συστήματός σας.
 */
public class MockServerException extends Exception {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final String body;

    public MockServerException(int status, String body, String message) {
        super(message);
        this.status = status;
        this.body = body;
    }

    /** Κωδικός HTTP, ή -1 όταν δεν υπήρξε απάντηση. */
    public int getStatus() {
        return status;
    }

    /** Το σώμα της απάντησης (συνήθως {"detail": "..."}), ή null. */
    public String getBody() {
        return body;
    }

    /** true όταν δεν υπήρξε απάντηση ή το σφάλμα είναι του server (5xx, 408, 429). */
    public boolean isTransient() {
        return status < 0 || status >= 500 || status == 408 || status == 429;
    }
}
