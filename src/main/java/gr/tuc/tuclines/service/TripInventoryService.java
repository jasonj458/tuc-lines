package gr.tuc.tuclines.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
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
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.ShipVehicleCapacity;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Απόθεμα θέσεων ανά δρομολόγιο (L1).
 *
 * <p>Διαθέσιμες θέσεις = χωρητικότητα του πλοίου του δρομολογίου μείον όσες έχουν
 * δεσμευτεί (σε εκκρεμότητα) ή εκδοθεί. Η ώρα έρχεται από το κοινό {@link SystemClock},
 * ώστε οι δεσμεύσεις να λήγουν και στην προσομοίωση (BR-08: 5 λεπτά).</p>
 *
 * <p>Η πρόσβαση στην κατάσταση του αποθέματος προστατεύεται από κλείδωμα, αλλά η
 * εξωτερική συναλλαγή στο {@link #settle} εκτελείται εκτός του καθολικού κλειδώματος
 * ώστε η αργή πληρωμή ενός δρομολογίου να μην μπλοκάρει τα υπόλοιπα.</p>
 */
public class TripInventoryService implements InventoryService {

    /** Διάρκεια προσωρινής δέσμευσης (BR-08). */
    public static final int HOLD_MINUTES = 5;

    /** Τι κρατά μια δέσμευση: τις θέσεις της, αν έχουν εκδοθεί εισιτήρια και αν εκκαθαρίζεται. */
    private static final class Allocation {
        final Hold hold;
        InventoryRequest request;
        boolean issued;
        boolean settling;
        boolean paymentUnresolved;
        Thread settlingThread;
        InventoryRequest pendingRequest;

        Allocation(Hold hold, InventoryRequest request) {
            this.hold = hold;
            this.request = request;
        }
    }

    private final Object lock = new Object();
    private final TripDAO trips;
    private final SystemConfig config;
    private final Map<String, Allocation> allocations = new LinkedHashMap<>();
    private int nextHoldNumber = 1;

    public TripInventoryService(TripDAO trips) {
        this(trips, new SystemConfig(5, 3, 30));
    }

    public TripInventoryService(TripDAO trips, SystemConfig config) {
        this.trips = Objects.requireNonNull(trips, "trips");
        this.config = Objects.requireNonNull(config, "config");
    }

    /** Οι ίδιες ρυθμίσεις που χρησιμοποιεί το απόθεμα και η διαχείριση. */
    public SystemConfig systemConfig() {
        return config;
    }

    Hold recover(String bookingCode, Hold saved, InventoryRequest request, boolean issued) {
        return recover(bookingCode, saved, request, issued, false);
    }

    Hold recover(String bookingCode, Hold saved, InventoryRequest request, boolean issued,
            boolean paymentUnresolved) {
        synchronized (lock) {
            var hold = new Hold("recovered-" + bookingCode, saved.tripCode(), saved.createdAt(), saved.expiresAt());
            try {
                if (issued || paymentUnresolved || !isExpired(new Allocation(hold, request))) {
                    requireRoom(findTrip(hold.tripCode()), null, request);
                }
            } catch (BookingException inconsistent) {
                throw new IllegalStateException("Δεν αποκαθίσταται το απόθεμα της " + bookingCode, inconsistent);
            }
            var allocation = new Allocation(hold, request);
            allocation.issued = issued;
            allocation.paymentUnresolved = paymentUnresolved;
            allocations.put(hold.holdId(), allocation);
            return hold;
        }
    }

    void setPaymentUnresolved(String holdId, boolean unresolved) {
        synchronized (lock) {
            Allocation allocation = allocations.get(holdId);
            if (allocation != null) {
                allocation.paymentUnresolved = unresolved;
            }
        }
    }

    void withCompatibleShip(List<Trip> sailings, Ship candidate, Runnable change) throws BookingException {
        synchronized (lock) {
            for (Trip trip : sailings) {
                var seats = new EnumMap<SeatCategory, Long>(SeatCategory.class);
                var vehicles = new EnumMap<VehicleCategory, Long>(VehicleCategory.class);
                freeSpace(trip, candidate, null, seats, vehicles);
                if (seats.values().stream().anyMatch(quantity -> quantity < 0)
                        || vehicles.values().stream().anyMatch(quantity -> quantity < 0)) {
                    throw new BookingException("Το πλοίο δεν χωρά τις κρατήσεις του " + trip.getTripCode() + ".",
                            BookingException.Reason.NO_AVAILABILITY);
                }
            }
            change.run();
        }
    }

    @Override
    public Availability availability(String tripCode) throws BookingException {
        synchronized (lock) {
            Trip trip = findTrip(tripCode);
            Map<SeatCategory, Long> seats = new EnumMap<>(SeatCategory.class);
            Map<VehicleCategory, Long> vehicles = new EnumMap<>(VehicleCategory.class);
            freeSpace(trip, null, seats, vehicles);
            return new Availability(tripCode, clampToIntMap(seats), clampToIntMap(vehicles), salesOpen(trip));
        }
    }

    @Override
    public Hold hold(String tripCode, InventoryRequest request, Duration duration, LocalDateTime latestExpiry)
            throws BookingException {
        if (request == null || duration == null || duration.isNegative() || duration.isZero() || latestExpiry == null) {
            throw invalid("Λείπει το αίτημα ή το χρονικό όριο της δέσμευσης.");
        }
        synchronized (lock) {
            Trip trip = findTrip(tripCode);
            if (!salesOpenFor(trip, request)) {
                throw new BookingException("Οι πωλήσεις του δρομολογίου έχουν κλείσει.",
                        BookingException.Reason.SALES_CLOSED);
            }
            LocalDateTime now = now();
            if (now.isAfter(latestExpiry)) {
                throw expired();
            }
            requireRoom(trip, null, request);

            // Λήγει μετά τη διάρκεια (5 λεπτά για πελάτη) ή νωρίτερα, αν το ζητά ο καλών
            // (π.χ. λήξη κλειδώματος τιμής ή αναχώρηση του πλοίου).
            LocalDateTime expiresAt = now.plus(duration);
            if (latestExpiry.isBefore(expiresAt)) {
                expiresAt = latestExpiry;
            }
            Hold hold = new Hold("H" + nextHoldNumber++, tripCode, now, expiresAt);
            allocations.put(hold.holdId(), new Allocation(hold, request));
            return hold;
        }
    }

    @Override
    public void release(String holdId) throws BookingException {
        synchronized (lock) {
            Allocation allocation = awaitNotSettling(holdId);
            if (allocation.issued) {
                // Οι εκδομένες θέσεις ελευθερώνονται μόνο με ακύρωση (settle).
                throw new BookingException("Τα εισιτήρια έχουν εκδοθεί· απαιτείται ακύρωση.",
                        BookingException.Reason.NOT_CANCELLABLE);
            }
            allocations.remove(holdId);
        }
    }

    /**
     * Ελέγχει πρώτα ότι χωρούν οι νέες θέσεις, μετά τρέχει τη συναλλαγή εκτός κλειδώματος
     * και μόνο αν πετύχει αλλάζει τις θέσεις. Αν η συναλλαγή αποτύχει, η δέσμευση μένει όπως ήταν.
     */
    @Override
    public void settle(String holdId, Optional<InventoryRequest> remaining, Settlement settlement)
            throws BookingException {
        Objects.requireNonNull(remaining, "remaining");
        Objects.requireNonNull(settlement, "settlement");
        Allocation allocation;
        synchronized (lock) {
            allocation = awaitNotSettling(holdId);
            if (!allocation.issued && isExpired(allocation)) {
                allocations.remove(holdId);
                throw expired();
            }
            Trip trip = findTrip(allocation.hold.tripCode());
            if (!allocation.issued && !salesOpenFor(trip, remaining.orElse(allocation.request))) {
                // Η έκδοση γίνεται μόνο όσο οι πωλήσεις είναι ανοιχτές· η ακύρωση επιτρέπεται πάντα.
                throw new BookingException("Οι πωλήσεις του δρομολογίου έκλεισαν.", BookingException.Reason.SALES_CLOSED);
            }
            if (remaining.isPresent()) {
                requireRoom(trip, holdId, remaining.get());
            }
            allocation.settling = true;
            allocation.settlingThread = Thread.currentThread();
            allocation.pendingRequest = remaining.orElse(null);
        }

        boolean succeeded = false;
        try {
            settlement.run();       // π.χ. χρέωση ή επιστροφή· εκτός κλειδώματος
            succeeded = true;
        } finally {
            synchronized (lock) {
                allocation.settling = false;
                allocation.settlingThread = null;
                allocation.pendingRequest = null;
                if (succeeded) {
                    if (remaining.isEmpty()) {
                        allocations.remove(holdId);         // πλήρης ακύρωση: όλες οι θέσεις ελεύθερες
                    } else {
                        allocation.request = remaining.get();
                        allocation.issued = true;           // πλέον δεν λήγει
                    }
                }
                lock.notifyAll();
            }
        }
    }

    // ---------------- Βοηθητικές ----------------

    private Allocation awaitNotSettling(String holdId) throws BookingException {
        while (true) {
            Allocation allocation = find(holdId);
            if (!allocation.settling) {
                return allocation;
            }
            if (allocation.settlingThread == Thread.currentThread()) {
                throw new IllegalStateException("Recursive operation on settling hold " + holdId);
            }
            try {
                lock.wait();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BookingException("Η ενέργεια διακόπηκε.", BookingException.Reason.INVALID_REQUEST, e);
            }
        }
    }

    /**
     * Γεμίζει τους χάρτες με τις ελεύθερες θέσεις του δρομολογίου.
     * Η δέσμευση {@code skipHoldId} δεν αφαιρείται (χρήσιμο όταν αλλάζει η ίδια).
     */
    private void freeSpace(Trip trip, String skipHoldId, Map<SeatCategory, Long> seats,
            Map<VehicleCategory, Long> vehicles) {
        freeSpace(trip, trip.getShip(), skipHoldId, seats, vehicles);
    }

    private void freeSpace(Trip trip, Ship ship, String skipHoldId, Map<SeatCategory, Long> seats,
            Map<VehicleCategory, Long> vehicles) {
        // Ληγμένες δεσμεύσεις ελευθερώνονται, εκτός αν εκκαθαρίζονται ήδη.
        allocations.values().removeIf(a -> !a.issued && !a.settling && !a.paymentUnresolved && isExpired(a));
        for (ShipSeatCapacity capacity : ship.getSeatCapacities()) {
            seats.merge(capacity.getSeatCategory(), (long) capacity.getTotalSeats(), TripInventoryService::saturatingAdd);
        }
        for (ShipVehicleCapacity capacity : ship.getVehicleCapacities()) {
            vehicles.merge(capacity.getVehicleCategory(), (long) capacity.getTotalSpots(),
                    TripInventoryService::saturatingAdd);
        }
        for (Allocation allocation : allocations.values()) {
            if (allocation.hold.tripCode().equals(trip.getTripCode())
                    && !allocation.hold.holdId().equals(skipHoldId)) {
                if (!allocation.settling || allocation.pendingRequest == null) {
                    take(allocation.request, seats, vehicles);
                } else {
                    takeMax(allocation.request, allocation.pendingRequest, seats, vehicles);
                }
            }
        }
    }

    /** Αφαιρεί τις θέσεις του αιτήματος από τους χάρτες χωρίς υπερχείλιση. */
    private static void take(InventoryRequest request, Map<SeatCategory, Long> seats,
            Map<VehicleCategory, Long> vehicles) {
        for (SeatRequest seat : request.seats()) {
            seats.merge(seat.category(), -(long) seat.count(), TripInventoryService::saturatingAdd);
        }
        for (VehicleRequest vehicle : request.vehicles()) {
            vehicles.merge(vehicle.category(), -1L, TripInventoryService::saturatingAdd);
        }
    }

    /**
     * Όσο εκκρεμεί αναβάθμιση/αλλαγή θέσεων, δεσμεύεται το μέγιστο ανά κατηγορία
     * μεταξύ παλιού και νέου αιτήματος, ώστε να μη διπλοκρατηθεί καμία θέση.
     */
    private static void takeMax(InventoryRequest current, InventoryRequest pending,
            Map<SeatCategory, Long> seats, Map<VehicleCategory, Long> vehicles) {
        Map<SeatCategory, Long> currSeats = new EnumMap<>(SeatCategory.class);
        Map<SeatCategory, Long> pendSeats = new EnumMap<>(SeatCategory.class);
        Map<VehicleCategory, Long> currVehicles = new EnumMap<>(VehicleCategory.class);
        Map<VehicleCategory, Long> pendVehicles = new EnumMap<>(VehicleCategory.class);
        accumulate(current, currSeats, currVehicles);
        accumulate(pending, pendSeats, pendVehicles);

        for (SeatCategory category : SeatCategory.values()) {
            long needed = Math.max(currSeats.getOrDefault(category, 0L), pendSeats.getOrDefault(category, 0L));
            if (needed > 0) {
                seats.merge(category, -needed, TripInventoryService::saturatingAdd);
            }
        }
        for (VehicleCategory category : VehicleCategory.values()) {
            long needed = Math.max(currVehicles.getOrDefault(category, 0L), pendVehicles.getOrDefault(category, 0L));
            if (needed > 0) {
                vehicles.merge(category, -needed, TripInventoryService::saturatingAdd);
            }
        }
    }

    private static void accumulate(InventoryRequest request, Map<SeatCategory, Long> seats,
            Map<VehicleCategory, Long> vehicles) {
        for (SeatRequest seat : request.seats()) {
            seats.merge(seat.category(), (long) seat.count(), TripInventoryService::saturatingAdd);
        }
        for (VehicleRequest vehicle : request.vehicles()) {
            vehicles.merge(vehicle.category(), 1L, TripInventoryService::saturatingAdd);
        }
    }

    /** BR-07: όλα τα ζητούμενα πρέπει να χωρούν μαζί, αλλιώς τίποτα. */
    private void requireRoom(Trip trip, String skipHoldId, InventoryRequest request) throws BookingException {
        Map<SeatCategory, Long> seats = new EnumMap<>(SeatCategory.class);
        Map<VehicleCategory, Long> vehicles = new EnumMap<>(VehicleCategory.class);
        freeSpace(trip, skipHoldId, seats, vehicles);
        take(request, seats, vehicles);
        boolean fits = seats.values().stream().allMatch(free -> free >= 0L)
                && vehicles.values().stream().allMatch(free -> free >= 0L);
        if (!fits) {
            throw new BookingException("Δεν υπάρχουν αρκετές ελεύθερες θέσεις.",
                    BookingException.Reason.NO_AVAILABILITY);
        }
    }

    private static long saturatingAdd(long a, long b) {
        try {
            return Math.addExact(a, b);
        } catch (ArithmeticException overflow) {
            return b >= 0L ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
    }

    private static <K> Map<K, Integer> clampToIntMap(Map<K, Long> source) {
        Map<K, Integer> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(key, clampToInt(value)));
        return result;
    }

    private static int clampToInt(long value) {
        if (value > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        if (value < Integer.MIN_VALUE) {
            return Integer.MIN_VALUE;
        }
        return (int) value;
    }

    /** Πωλήσεις ανοιχτές πριν από την αναχώρηση (BR-010: 30' επιβάτες, 60' οχήματα) και όσο το δρομολόγιο είναι ενεργό. */
    private boolean salesOpen(Trip trip) {
        TripStatus status = trip.getStatus();
        boolean openStatus = status == TripStatus.SCHEDULED || status == TripStatus.CHECK_IN_OPEN
                || status == TripStatus.DELAYED;
        LocalDateTime departure = trip.getDepartureDateTime();
        LocalDateTime time = now();
        boolean closingCheckIn = status == TripStatus.CHECK_IN_CLOSED
                && time.equals(departure.minusMinutes(config.getCheckInCloseMinutesBefore()));
        return (openStatus || closingCheckIn) && time.isBefore(departure)
                && !time.isAfter(departure.minusMinutes(config.getPassengerSalesCloseMinutes()));
    }

    private boolean salesOpenFor(Trip trip, InventoryRequest request) {
        if (!salesOpen(trip)) {
            return false;
        }
        if (request != null && !request.vehicles().isEmpty()) {
            return !now().isAfter(trip.getDepartureDateTime().minusMinutes(config.getVehicleSalesCloseMinutes()));
        }
        return true;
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
