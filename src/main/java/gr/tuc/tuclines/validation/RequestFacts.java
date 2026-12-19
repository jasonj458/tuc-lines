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
 * @param type            το είδος του αιτήματος
 * @param agencyExists    υπάρχει το πρακτορείο
 * @param tripBookable    το δρομολόγιο υπάρχει και δεν έχει αναχωρήσει ή ακυρωθεί
 * @param seatsRequested  πόσες θέσεις ζητά το αίτημα
 * @param seatsAvailable  πόσες θέσεις είναι διαθέσιμες στο δρομολόγιο
 * @param amount          το ποσό που θα χρεωθεί στο wallet του πρακτορείου
 * @param availableCredit η πίστωση που απομένει (creditLimit - currentDebt)
 */
public record RequestFacts(
        AgencyRequestType type,
        boolean agencyExists,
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
