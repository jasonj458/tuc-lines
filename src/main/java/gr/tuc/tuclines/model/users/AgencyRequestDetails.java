package gr.tuc.tuclines.model.users;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;

/**
 * Το περιεχόμενο ενός αιτήματος πρακτορείου (§3.2 του οδηγού των mock services).
 * Κάθε είδος αιτήματος χρησιμοποιεί μόνο τα δικά του πεδία· τα υπόλοιπα είναι κενά.
 *
 * <ul>
 *   <li>RESERVE (BOOK): {@code sailingId}, {@code accommodations}, {@code vehicleCounts},
 *       {@code infantsWithoutSeat}</li>
 *   <li>ISSUE: {@code passengers}, {@code vehicles}</li>
 *   <li>CANCEL: {@code passengerIndexes}, {@code vehicleIndexes} (κενά = όλη η κράτηση)</li>
 *   <li>SETTLEMENT: {@code amount}, {@code paymentReference}</li>
 * </ul>
 * Τα RESERVE, ISSUE και CANCEL της ίδιας κράτησης συνδέονται με το {@code agencyRef}.
 *
 * @param problem αν το αίτημα ήρθε ελλιπές ή άκυρο, ο λόγος (θα απορριφθεί με αυτόν)· αλλιώς {@code null}
 */
public record AgencyRequestDetails(
        String agencyRef,
        String sailingId,
        List<Accommodation> accommodations,
        List<VehicleCount> vehicleCounts,
        int infantsWithoutSeat,
        List<Passenger> passengers,
        List<Vehicle> vehicles,
        List<Integer> passengerIndexes,
        List<Integer> vehicleIndexes,
        BigDecimal amount,
        String paymentReference,
        String problem) {

    /** Μια γραμμή δέσμευσης, π.χ. 1 τετράκλινη καμπίνα ή 2 θέσεις καταστρώματος. */
    public record Accommodation(SeatCategory category, int quantity, int occupantsPerCabin) {
    }

    /** Πόσα οχήματα μιας κατηγορίας δεσμεύονται. */
    public record VehicleCount(VehicleCategory category, int quantity) {
    }

    /**
     * Επιβάτης της έκδοσης. {@code accommodationIndex}: σε ποια γραμμή της δέσμευσης ανήκει
     * ({@code null} για βρέφος χωρίς θέση). {@code cabinNo}: ποια καμπίνα της γραμμής (1, 2, …).
     */
    public record Passenger(int index, String fullName, LocalDate birthDate, String idDocument,
            PassengerCategory category, String discountDocument, Integer accommodationIndex, Integer cabinNo) {
    }

    /** Όχημα της έκδοσης· ο οδηγός είναι ο επιβάτης με {@code driverIndex}. */
    public record Vehicle(int index, VehicleCategory category, String plateNumber, int driverIndex) {
    }

    public AgencyRequestDetails {
        accommodations = accommodations == null ? List.of() : List.copyOf(accommodations);
        vehicleCounts = vehicleCounts == null ? List.of() : List.copyOf(vehicleCounts);
        passengers = passengers == null ? List.of() : List.copyOf(passengers);
        vehicles = vehicles == null ? List.of() : List.copyOf(vehicles);
        passengerIndexes = passengerIndexes == null ? List.of() : List.copyOf(passengerIndexes);
        vehicleIndexes = vehicleIndexes == null ? List.of() : List.copyOf(vehicleIndexes);
    }

    /** Αίτημα που ήρθε ελλιπές: κρατάμε μόνο τον λόγο, για να απορριφθεί με αυτόν. */
    public static AgencyRequestDetails invalid(String agencyRef, String problem) {
        return new AgencyRequestDetails(agencyRef, null, null, null, 0, null, null, null, null, null, null, problem);
    }
}
