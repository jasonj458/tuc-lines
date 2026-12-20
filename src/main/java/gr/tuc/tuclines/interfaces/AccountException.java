package gr.tuc.tuclines.interfaces;

import java.util.Objects;

/** Αποτυχία εγγραφής, σύνδεσης ή αλλαγής προφίλ. Ο {@link Reason} επιτρέπει στο GUI συγκεκριμένο μήνυμα. */
public class AccountException extends Exception {

    private static final long serialVersionUID = 1L;

    public enum Reason {
        INVALID_DETAILS,        // λείπει ή είναι άκυρο ένα στοιχείο
        USERNAME_TAKEN,         // υπάρχει ήδη λογαριασμός με αυτό το όνομα χρήστη
        BAD_CREDENTIALS,        // λάθος όνομα χρήστη ή κωδικός (δεν λέμε ποιο από τα δύο)
        NOT_LOGGED_IN           // δεν υπάρχει συνεδρία πελάτη
    }

    private final Reason reason;

    public AccountException(String message, Reason reason) {
        super(message);
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    public Reason reason() {
        return reason;
    }
}
