package gr.tuc.tuclines.model.users;

/**
 * Τα τέσσερα είδη αιτήματος πρακτορείου, όπως τα στέλνει η υπηρεσία getAgencyRequests.
 */
public enum AgencyRequestType {
    /** Δέσμευση θέσεων, χωρίς ονόματα επιβατών. */
    RESERVE,
    /** Έκδοση εισιτηρίων για μια δέσμευση. */
    ISSUE,
    /** Ακύρωση δέσμευσης ή εισιτηρίων. */
    CANCEL,
    /** Εξόφληση οφειλής του πρακτορείου. */
    SETTLEMENT
}
