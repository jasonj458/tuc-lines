package gr.tuc.tuclines.model.booking;

import gr.tuc.tuclines.model.network.SeatCategory;

import java.time.LocalDate;
import java.util.Objects;

/** Εισιτήριο επιβάτη (Σχ. 8.3). */
public class PassengerTicket extends Ticket {

    private String fullName;                    // αλλάζει με διόρθωση ονόματος (UC-18)
    private final String idDocument;
    private PassengerCategory passengerCategory; // αλλάζει με αλλαγή κατηγορίας επιβάτη (UC-03)
    private String discountDocumentNumber;      // [0..1]
    private String specialNeeds;                // [0..1]
    private SeatCategory seatCategory;          // αλλάζει με αλλαγή κατηγορίας (UC-17)
    private String seatNumber;                  // [0..1]
    private LocalDate dateOfBirth;              // προαιρετική ημερομηνία γέννησης για έλεγχο ηλικίας (BR-14)

    private boolean temporarilyOut;             // βγήκε προσωρινά μετά το check-in (FR-49)

    // PassengerTicket 0..* -- 0..1 DiscountRule «applies»
    private DiscountRule discountRule;

    public PassengerTicket(String ticketNumber, String fullName, String idDocument,
            PassengerCategory passengerCategory, SeatCategory seatCategory) {
        super(ticketNumber);
        this.fullName = Objects.requireNonNull(fullName, "fullName is required");
        this.idDocument = Objects.requireNonNull(idDocument, "idDocument is required");
        this.passengerCategory = Objects.requireNonNull(passengerCategory, "passengerCategory is required");
        this.seatCategory = Objects.requireNonNull(seatCategory, "seatCategory is required");
    }

    /** Προσωρινή έξοδος μετά το check-in. Το check-in μένει έγκυρο, δεν γίνεται δεύτερο (BR-011). */
    public void leaveTemporarily() {
        if (!isPresent()) {
            throw new IllegalStateException("only a passenger who is present can leave temporarily");
        }
        temporarilyOut = true;
    }

    /** Επανείσοδος επιβάτη που είχε βγει προσωρινά. */
    public void reenter() {
        if (!temporarilyOut) {
            throw new IllegalStateException("the passenger is not temporarily out");
        }
        temporarilyOut = false;
    }

    /** Όποιος είναι έξω στο κλείσιμο του check-in δεν μπαίνει στη λίστα επιβίβασης. */
    @Override
    public boolean isPresent() {
        return super.isPresent() && !temporarilyOut;
    }

    public void setFullName(String fullName) {
        this.fullName = Objects.requireNonNull(fullName, "fullName is required");
    }

    public void setSeatCategory(SeatCategory seatCategory) {
        this.seatCategory = Objects.requireNonNull(seatCategory, "seatCategory is required");
    }

    public void setPassengerCategory(PassengerCategory passengerCategory) {
        this.passengerCategory = Objects.requireNonNull(passengerCategory, "passengerCategory is required");
    }

    public void setSeatNumber(String seatNumber) { this.seatNumber = seatNumber; }
    public void setDiscountDocumentNumber(String number) { this.discountDocumentNumber = number; }
    public void setSpecialNeeds(String specialNeeds) { this.specialNeeds = specialNeeds; }
    public void setDiscountRule(DiscountRule discountRule) { this.discountRule = discountRule; }
    public void setDateOfBirth(LocalDate dateOfBirth) { this.dateOfBirth = dateOfBirth; }

    public String getFullName() { return fullName; }
    public String getIdDocument() { return idDocument; }
    public PassengerCategory getPassengerCategory() { return passengerCategory; }
    public String getDiscountDocumentNumber() { return discountDocumentNumber; }
    public String getSpecialNeeds() { return specialNeeds; }
    public SeatCategory getSeatCategory() { return seatCategory; }
    public String getSeatNumber() { return seatNumber; }
    public DiscountRule getDiscountRule() { return discountRule; }
    public boolean isTemporarilyOut() { return temporarilyOut; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
}
