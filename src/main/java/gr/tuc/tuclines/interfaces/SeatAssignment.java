package gr.tuc.tuclines.interfaces;

import java.util.Objects;

/**
 * Μία θέση που δόθηκε σε αποτέλεσμα αιτήματος πρακτορείου ({@code assignments} του postResults).
 *
 * <p>Ο οδηγός δείχνει δύο μορφές: ανά επιβάτη ({@code passengerIndex}, {@code seat}) για το ISSUE
 * και ανά κατηγορία θέσεων ({@code accommodationIndex}, {@code unit}, {@code seat}) για το RESERVE.
 * Τα πεδία που δεν αφορούν τη μορφή είναι {@code null}.</p>
 *
 * @param passengerIndex     η θέση του επιβάτη στο αίτημα ή {@code null}
 * @param accommodationIndex η θέση της κατηγορίας στο αίτημα ή {@code null}
 * @param unit               η μονάδα της κατηγορίας (π.χ. 1η καμπίνα) ή {@code null}
 * @param seat               ο αριθμός θέσης ή καμπίνας
 */
public record SeatAssignment(Integer passengerIndex, Integer accommodationIndex, Integer unit, String seat) {

    public SeatAssignment {
        Objects.requireNonNull(seat, "seat");
        if (seat.isBlank()) {
            throw new IllegalArgumentException("seat must not be blank");
        }
        if (passengerIndex != null) {
            if (passengerIndex < 0 || accommodationIndex != null || unit != null) {
                throw new IllegalArgumentException("Invalid passenger assignment");
            }
        } else if (accommodationIndex == null || accommodationIndex < 0 || unit == null || unit < 1) {
            throw new IllegalArgumentException("Invalid accommodation assignment");
        }
    }

    /** Θέση επιβάτη, π.χ. {@code {"passengerIndex": 0, "seat": "4012"}}. */
    public static SeatAssignment forPassenger(int passengerIndex, String seat) {
        return new SeatAssignment(passengerIndex, null, null, seat);
    }

    /** Θέση κατηγορίας, π.χ. {@code {"accommodationIndex": 0, "unit": 1, "seat": "4003"}}. */
    public static SeatAssignment forAccommodation(int accommodationIndex, int unit, String seat) {
        return new SeatAssignment(null, accommodationIndex, unit, seat);
    }
}
