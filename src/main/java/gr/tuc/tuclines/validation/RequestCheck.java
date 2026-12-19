package gr.tuc.tuclines.validation;

import gr.tuc.tuclines.model.users.AgencyRequestType;

import java.util.Optional;
import java.util.Set;

/**
 * Chain of Responsibility: ένας κρίκος της αλυσίδας ελέγχων ενός αιτήματος πρακτορείου.
 *
 * Πρόβλημα που λύνει: κάθε αίτημα περνά από ελέγχους (υπάρχει το πρακτορείο, ισχύει το
 * δρομολόγιο, υπάρχουν θέσεις, φτάνει η πίστωση) και απαντάμε ACCEPTED ή REJECTED με λόγο.
 * Αντί για μία μεγάλη μέθοδο με πολλά if, κάθε έλεγχος είναι ξεχωριστή κλάση. Ο κρίκος είτε
 * απορρίπτει με λόγο είτε περνά το αίτημα στον επόμενο. Νέος έλεγχος = νέος κρίκος,
 * χωρίς αλλαγή στους άλλους.
 */
public abstract class RequestCheck {

    private RequestCheck next;

    /** Ορίζει τον επόμενο κρίκο και τον επιστρέφει, ώστε οι κρίκοι να συνδέονται διαδοχικά. */
    public RequestCheck setNext(RequestCheck next) {
        this.next = next;
        return next;
    }

    /**
     * Περνά το αίτημα από αυτόν τον κρίκο και μετά από τους επόμενους.
     *
     * @return ο λόγος απόρριψης από τον πρώτο κρίκο που απορρίπτει, ή κενό αν περνά όλους
     */
    public final Optional<String> check(RequestFacts facts) {
        if (appliesTo().contains(facts.type())) {
            Optional<String> rejection = test(facts);
            if (rejection.isPresent()) {
                return rejection;           // η αλυσίδα σταματά εδώ
            }
        }
        return next == null ? Optional.empty() : next.check(facts);
    }

    /** Τα είδη αιτημάτων που ελέγχει αυτός ο κρίκος. Στα υπόλοιπα απλώς προωθεί. */
    protected abstract Set<AgencyRequestType> appliesTo();

    /** Ο έλεγχος του κρίκου: λόγος απόρριψης ή κενό αν το αίτημα είναι εντάξει. */
    protected abstract Optional<String> test(RequestFacts facts);

    /** Βοηθητική: απόρριψη με λόγο. */
    protected static Optional<String> reject(String reason) {
        return Optional.of(reason);
    }
}
