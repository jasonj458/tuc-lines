package gr.tuc.tuclines.interfaces;

import java.time.LocalDate;
import java.util.List;

import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/**
 * Λογαριασμοί πελατών (UC-05 εγγραφή, UC-06 σύνδεση, UC-02 προφίλ).
 *
 * <p>Η υπηρεσία δεν κρατά συνεδρία: το {@code login} επιστρέφει ποιος είναι ο χρήστης και ο ρόλος του, και
 * το GUI θυμάται το όνομά του. Οι κλήσεις προφίλ αφορούν πάντα τον πελάτη της ενεργής συνεδρίας.</p>
 */
public interface AccountService {

    /** Ρόλοι του συστήματος. */
    enum Role { CUSTOMER, PORT_STAFF, ADMIN }

    /** Ο συνδεδεμένος χρήστης: αρκεί για να διαλέξει το GUI την αρχική οθόνη. */
    record AccountInfo(String username, Role role) { }

    /** Τα στοιχεία της εγγραφής πελάτη (UC-05). */
    record RegistrationRequest(String username, String password, String fullName, String email, String phone,
            ChannelType notificationChannel, LocalDate dateOfBirth) { }

    /** Τα στοιχεία του προφίλ που αλλάζει ο πελάτης (UC-02). Ο κωδικός και το όνομα χρήστη δεν αλλάζουν εδώ. */
    record ProfileUpdate(String fullName, String email, String phone, String billingDetails,
            ChannelType notificationChannel) { }

    /** Μέθοδος πληρωμής όπως τη βλέπει το GUI: αντίγραφο, όχι το αντικείμενο του μοντέλου. */
    record PaymentMethodView(PaymentMethodType type, String details, boolean isDefault) { }

    /** Το προφίλ όπως το βλέπει το GUI· χωρίς τον κωδικό και χωρίς αντικείμενα του μοντέλου. */
    record Profile(String username, String fullName, String email, String phone, String billingDetails,
            ChannelType notificationChannel, List<PaymentMethodView> paymentMethods) { }

    /** Δημιουργεί λογαριασμό πελάτη. */
    AccountInfo register(RegistrationRequest request) throws AccountException;

    /** Ταυτοποιεί χρήστη και επιστρέφει τον ρόλο του. */
    AccountInfo login(String username, String password) throws AccountException;

    /** Το προφίλ του συνδεδεμένου πελάτη. */
    Profile profile() throws AccountException;

    /** Αντικαθιστά τα στοιχεία επικοινωνίας και την προτίμηση ειδοποιήσεων. */
    Profile updateProfile(ProfileUpdate update) throws AccountException;

    /** Αλλάζει τον κωδικό του συνδεδεμένου πελάτη· ζητά και τον τρέχοντα (FR-03). */
    Profile changePassword(String currentPassword, String newPassword) throws AccountException;

    /**
     * Προσθέτει ή αλλάζει τη μέθοδο πληρωμής του τύπου· αν {@code makeDefault}, γίνεται η προεπιλεγμένη.
     * Από μια κάρτα αποθηκεύονται μόνο τα 4 τελευταία ψηφία (NFR-011).
     */
    Profile savePaymentMethod(PaymentMethodType type, String details, boolean makeDefault)
            throws AccountException;

    /** Αφαιρεί τη μέθοδο πληρωμής του τύπου (αν υπάρχει). */
    Profile removePaymentMethod(PaymentMethodType type) throws AccountException;
}
