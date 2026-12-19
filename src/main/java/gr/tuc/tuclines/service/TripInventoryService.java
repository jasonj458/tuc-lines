package gr.tuc.tuclines.service;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import gr.tuc.tuclines.interfaces.Availability;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.Hold;
import gr.tuc.tuclines.interfaces.InventoryRequest;
import gr.tuc.tuclines.interfaces.InventoryService;
import gr.tuc.tuclines.interfaces.SeatRequest;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.ShipVehicleCapacity;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Απόθεμα θέσεων ανά δρομολόγιο (L1).
 *
 * <p>Διαθέσιμες θέσεις = χωρητικότητα του πλοίου του δρομολογίου μείον όσες έχουν
 * δεσμευτεί (σε εκκρεμότητα) ή εκδοθεί. Η ώρα έρχεται από το κοινό {@link SystemClock},
 * ώστε οι δεσμεύσεις να λήγουν και στην προσομοίωση (BR-08: 5 λεπτά).</p>
 *
 * <p>Όλες οι μέθοδοι είναι synchronized: μία ενέργεια τη φορά, οπότε δύο πελάτες
 * δεν μπορούν να πάρουν την ίδια τελευταία θέση.</p>
 */
public class TripInventoryService implements InventoryService {

    /** Διάρκεια προσωρινής δέσμευσης (BR-08). */
    public static final int HOLD_MINUTES = 5;

    /** Τι κρατά μια δέσμευση: τις θέσεις της και αν έχουν ήδη εκδοθεί εισιτήρια. */
    private static final class Allocation {
        final Hold hold;
        InventoryRequest request;
        boolean issued;

        Allocation(Hold hold, InventoryRequest request) {
            this.hold = hold;
            this.request = request;
        }
    }

    private final TripDAO trips;
    private final Map<String, Allocation> allocations = new LinkedHashMap<>();
    private int nextHoldNumber = 1;

    public TripInventoryService(TripDAO trips) {
        this.trips = Objects.requireNonNull(trips, "trips");
    }

    @Override
    public synchronized Availability availability(String tripCode) throws BookingException {
        Trip trip = findTrip(tripCode);
        Map<SeatCategory, Integer> seats = new EnumMap<>(SeatCategory.class);
        Map<VehicleCategory, Integer> vehicles = new EnumMap<>(VehicleCategory.class);
        freeSpace(trip, null, seats, vehicles);
        return new Availability(tripCode, seats, vehicles, salesOpen(trip));
    }

    @Override
    public synchronized Hold hold(String tripCode, InventoryRequest request, LocalDateTime latestExpiry)
            throws BookingException {
        if (request == null || latestExpiry == null) {
            throw invalid("Λείπει το αίτημα ή το χρονικό όριο της δέσμευσης.");
        }
        Trip trip = findTrip(tripCode);
        if (!salesOpen(trip)) {
            throw new BookingException("Οι πωλήσεις του δρομολογίου έχουν κλείσει.",
                    BookingException.Reason.SALES_CLOSED);
        }
        LocalDateTime now = now();
        if (now.isAfter(latestExpiry)) {
            throw expired();
        }
        requireRoom(trip, null, request);

        // Λήγει στα 5 λεπτά ή νωρίτερα, αν το ζητά ο καλών (π.χ. λήξη κλειδώματος τιμής).
        LocalDateTime expiresAt = now.plusMinutes(HOLD_MINUTES);
        if (latestExpiry.isBefore(expiresAt)) {
            expiresAt = latestExpiry;
        }
        Hold hold = new Hold("H" + nextHoldNumber++, tripCode, now, expiresAt);
        allocations.put(hold.holdId(), new Allocation(hold, request));
        return hold;
    }

    @Override
    public synchronized void release(String holdId) throws BookingException {
        Allocation allocation = find(holdId);
        if (allocation.issued) {
            // Οι εκδομένες θέσεις ελευθερώνονται μόνο με ακύρωση (settle).
            throw new BookingException("Τα εισιτήρια έχουν εκδοθεί· απαιτείται ακύρωση.",
                    BookingException.Reason.NOT_CANCELLABLE);
        }
        allocations.remove(holdId);
    }

    /**
     * Ελέγχει πρώτα ότι χωρούν οι νέες θέσεις, μετά τρέχει τη συναλλαγή και μόνο αν
     * πετύχει αλλάζει τις θέσεις. Αν η συναλλαγή αποτύχει, η δέσμευση μένει όπως ήταν.
     */
    @Override
    public synchronized void settle(String holdId, Optional<InventoryRequest> remaining, Settlement settlement)
            throws BookingException {
        Objects.requireNonNull(remaining, "remaining");
        Objects.requireNonNull(settlement, "settlement");
        Allocation allocation = find(holdId);
        if (!allocation.issued && isExpired(allocation)) {
            allocations.remove(holdId);
            throw expired();
        }
        Trip trip = findTrip(allocation.hold.tripCode());
        if (!allocation.issued && !salesOpen(trip)) {
            // Η έκδοση γίνεται μόνο όσο οι πωλήσεις είναι ανοιχτές· η ακύρωση επιτρέπεται πάντα.
            throw new BookingException("Οι πωλήσεις του δρομολογίου έκλεισαν.", BookingException.Reason.SALES_CLOSED);
        }
        if (remaining.isPresent()) {
            requireRoom(trip, holdId, remaining.get());
        }

        settlement.run();       // π.χ. χρέωση ή επιστροφή· αν πετάξει εξαίρεση, δεν αλλάζει τίποτα

        if (remaining.isEmpty()) {
            allocations.remove(holdId);         // πλήρης ακύρωση: όλες οι θέσεις ελεύθερες
        } else {
            allocation.request = remaining.get();
            allocation.issued = true;           // πλέον δεν λήγει
        }
    }

    // ---------------- Βοηθητικές ----------------

    /**
     * Γεμίζει τους χάρτες με τις ελεύθερες θέσεις του δρομολογίου.
     * Η δέσμευση {@code skipHoldId} δεν αφαιρείται (χρήσιμο όταν αλλάζει η ίδια).
     */
    private void freeSpace(Trip trip, String skipHoldId, Map<SeatCategory, Integer> seats,
            Map<VehicleCategory, Integer> vehicles) {
        allocations.values().removeIf(a -> !a.issued && isExpired(a));     // ληγμένες δεσμεύσεις ελευθερώνονται
        for (ShipSeatCapacity capacity : trip.getShip().getSeatCapacities()) {
            seats.merge(capacity.getSeatCategory(), capacity.getTotalSeats(), Integer::sum);
        }
        for (ShipVehicleCapacity capacity : trip.getShip().getVehicleCapacities()) {
            vehicles.merge(capacity.getVehicleCategory(), capacity.getTotalSpots(), Integer::sum);
        }
        for (Allocation allocation : allocations.values()) {
            if (allocation.hold.tripCode().equals(trip.getTripCode())
                    && !allocation.hold.holdId().equals(skipHoldId)) {
                take(allocation.request, seats, vehicles);
            }
        }
    }

    /** Αφαιρεί τις θέσεις του αιτήματος από τους χάρτες. */
    private static void take(InventoryRequest request, Map<SeatCategory, Integer> seats,
            Map<VehicleCategory, Integer> vehicles) {
        for (SeatRequest seat : request.seats()) {
            seats.merge(seat.category(), -seat.count(), Integer::sum);
        }
        for (VehicleRequest vehicle : request.vehicles()) {
            vehicles.merge(vehicle.category(), -1, Integer::sum);
        }
    }

    /** BR-07: όλα τα ζητούμενα πρέπει να χωρούν μαζί, αλλιώς τίποτα. */
    private void requireRoom(Trip trip, String skipHoldId, InventoryRequest request) throws BookingException {
        Map<SeatCategory, Integer> seats = new EnumMap<>(SeatCategory.class);
        Map<VehicleCategory, Integer> vehicles = new EnumMap<>(VehicleCategory.class);
        freeSpace(trip, skipHoldId, seats, vehicles);
        take(request, seats, vehicles);
        boolean fits = seats.values().stream().allMatch(free -> free >= 0)
                && vehicles.values().stream().allMatch(free -> free >= 0);
        if (!fits) {
            throw new BookingException("Δεν υπάρχουν αρκετές ελεύθερες θέσεις.",
                    BookingException.Reason.NO_AVAILABILITY);
        }
    }

    /** Πωλήσεις ανοιχτές πριν από την αναχώρηση και όσο το δρομολόγιο δεν έχει ακυρωθεί ή κλείσει. */
    private boolean salesOpen(Trip trip) {
        TripStatus status = trip.getStatus();
        boolean openStatus = status == TripStatus.SCHEDULED || status == TripStatus.CHECK_IN_OPEN
                || status == TripStatus.DELAYED;
        return openStatus && now().isBefore(trip.getDepartureDateTime());
    }

    private boolean isExpired(Allocation allocation) {
        return now().isAfter(allocation.hold.expiresAt());
    }

    private Trip findTrip(String tripCode) throws BookingException {
        if (tripCode == null || tripCode.isBlank()) {
            throw invalid("Λείπει ο κωδικός δρομολογίου.");
        }
        return trips.findById(tripCode).orElseThrow(() -> invalid("Άγνωστο δρομολόγιο " + tripCode + "."));
    }

    private Allocation find(String holdId) throws BookingException {
        Allocation allocation = holdId == null ? null : allocations.get(holdId);
        if (allocation == null) {
            throw new BookingException("Άγνωστη δέσμευση.", BookingException.Reason.HOLD_NOT_FOUND);
        }
        return allocation;
    }

    private static LocalDateTime now() {
        return SystemClock.getInstance().now();
    }

    private static BookingException expired() {
        return new BookingException("Η δέσμευση έληξε.", BookingException.Reason.HOLD_EXPIRED);
    }

    private static BookingException invalid(String message) {
        return new BookingException(message, BookingException.Reason.INVALID_REQUEST);
    }
}
