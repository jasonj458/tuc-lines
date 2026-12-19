package gr.tuc.tuclines.validation;

import gr.tuc.tuclines.model.users.AgencyRequestType;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Τα στοιχεία ενός αιτήματος πρακτορείου που χρειάζονται οι έλεγχοι.
 *
 * Τα συμπληρώνει ο καλών (το service που επεξεργάζεται τα αιτήματα), αφού ψάξει στα DAO:
 * ο κρίκος της αλυσίδας απλώς κρίνει, δεν ψάχνει πουθενά. Έτσι κάθε κρίκος δοκιμάζεται μόνος του.
 *
 * Προσοχή: οι έλεγχοι βλέπουν ένα στιγμιότυπο των δεδομένων. Η δέσμευση θέσεων και η χρέωση
 * του wallet πρέπει να ξαναελέγχουν και να εκτελούνται ατομικά στο service (π.χ. Agency.tryDebit),
 * αλλιώς δύο ταυτόχρονα αιτήματα θα περνούσαν και τα δύο τον έλεγχο.
 *
 * @param type            το είδος του αιτήματος
 * @param agencyExists    υπάρχει το πρακτορείο
 * @param ownsBooking     η κράτηση του αιτήματος ανήκει στο πρακτορείο (για ISSUE και CANCEL)
 * @param tripBookable    το δρομολόγιο δέχεται νέες πωλήσεις: υπάρχει και δεν έχει κλείσει το check-in,
 *                        αναχωρήσει ή ακυρωθεί
 * @param seatsRequested  πόσες θέσεις ζητά το αίτημα
 * @param seatsAvailable  πόσες θέσεις είναι διαθέσιμες. Ο καλών δίνει τον αριθμό που ισχύει για τις
 *                        κατηγορίες θέσεων του αιτήματος, π.χ. το μικρότερο διαθέσιμο ανά κατηγορία
 * @param amount          το ποσό που θα χρεωθεί στο wallet του πρακτορείου
 * @param availableCredit η πίστωση που απομένει (creditLimit - currentDebt)
 */
public record RequestFacts(
        AgencyRequestType type,
        boolean agencyExists,
        boolean ownsBooking,
        boolean tripBookable,
        int seatsRequested,
        int seatsAvailable,
        BigDecimal amount,
        BigDecimal availableCredit) {

    public RequestFacts {
        Objects.requireNonNull(type, "type is required");
        Objects.requireNonNull(amount, "amount is required");
        Objects.requireNonNull(availableCredit, "availableCredit is required");
    }
}
