package gr.tuc.tuclines.service.stub;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import gr.tuc.tuclines.interfaces.Availability;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.Hold;
import gr.tuc.tuclines.interfaces.InventoryRequest;
import gr.tuc.tuclines.interfaces.InventoryService;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;

/**
 * {@link InventoryService} με σταθερή χωρητικότητα πλοίου και δεσμεύσεις πέντε λεπτών.
 *
 * Οι εκδομένες θέσεις παραμένουν δεσμευμένες μέχρι την ακύρωση.
 */
public final class StubInventoryService implements InventoryService {

    private static final Map<SeatCategory, Integer> SEATS = Map.of(
            SeatCategory.DECK, 800,
            SeatCategory.NUMBERED_SEAT, 300,
            SeatCategory.CABIN_2_BED, 10,
            SeatCategory.CABIN_4_BED, 30);

    private static final Map<VehicleCategory, Integer> VEHICLES = Map.of(
            VehicleCategory.CAR, 150,
            VehicleCategory.MOTORCYCLE, 60,
            VehicleCategory.TRUCK, 25);


    private final Clock clock;
    private record Allocation(Hold hold, InventoryRequest request, boolean issued) {}

    private final Map<String, Allocation> holds = new LinkedHashMap<>();
    // Δεσμεύσεις που βρίσκονται σε συναλλαγή εκτός του κλειδώματος.
    private final Set<String> settling = new HashSet<>();
    private int holdSequence;

    /** Δημιουργεί το stub με το ρολόι του συστήματος. */
    public StubInventoryService() {
        this(Clock.systemDefaultZone());
    }

    /**
     * Δημιουργεί το stub με δεδομένο ρολόι, για ντετερμινιστικά tests.
     *
     * @param clock το ρολόι που δίνει την τρέχουσα ώρα
     */
    public StubInventoryService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public synchronized Availability availability(String tripCode) throws BookingException {
        requireText(tripCode, "tripCode");
        return availableAfter(tripCode, null, null, LocalDateTime.now(clock));
    }

    private Availability availableAfter(String trip, String replaced, InventoryRequest next,
            LocalDateTime now) throws BookingException {
        holds.values().removeIf(a -> !a.issued() && !settling.contains(a.hold().holdId())
                && now.isAfter(a.hold().expiresAt()));
        var seats = new EnumMap<>(SEATS);
        var vehicles = new EnumMap<>(VEHICLES);
        for (Allocation allocation : holds.values()) {
            Hold hold = allocation.hold();
            if (trip.equals(hold.tripCode()) && !hold.holdId().equals(replaced)) {
                subtract(allocation.request(), seats, vehicles);
            }
        }
        if (next != null) {
            subtract(next, seats, vehicles);
        }
        return new Availability(trip, seats, vehicles, true);
    }

    private static void subtract(InventoryRequest request, Map<SeatCategory, Integer> seats,
            Map<VehicleCategory, Integer> vehicles) throws BookingException {
        for (var seat : request.seats()) {
            // long ώστε το άθροισμα να μην μπορεί να υπερχειλίσει για μεγάλα counts.
            long remaining = (long) seats.getOrDefault(seat.category(), 0) - seat.count();
            if (remaining < 0) {
                throw new BookingException("Ανεπαρκείς θέσεις.", BookingException.Reason.NO_AVAILABILITY);
            }
            seats.put(seat.category(), Math.toIntExact(remaining));
        }
        for (var vehicle : request.vehicles()) {
            if (vehicles.merge(vehicle.category(), -1, Integer::sum) < 0) {
                throw new BookingException("Ανεπαρκείς θέσεις γκαράζ.", BookingException.Reason.NO_AVAILABILITY);
            }
        }
    }

    @Override
    public synchronized Hold hold(String tripCode, InventoryRequest request, Duration duration,
            LocalDateTime latestExpiry) throws BookingException {
        requireText(tripCode, "tripCode");
        if (request == null || duration == null || duration.isNegative() || duration.isZero()
                || latestExpiry == null) {
            throw new BookingException("Λείπει η δέσμευση ή το χρονικό όριο.",
                    BookingException.Reason.INVALID_REQUEST);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (now.isAfter(latestExpiry)) {
            throw new BookingException("Ληγμένη δέσμευση.", BookingException.Reason.HOLD_EXPIRED);
        }
        availableAfter(tripCode, null, request, now);
        LocalDateTime defaultExpiry = now.plus(duration);
        LocalDateTime expiresAt = latestExpiry.isBefore(defaultExpiry) ? latestExpiry : defaultExpiry;
        Hold hold = new Hold("H" + (++holdSequence), tripCode, now, expiresAt);
        holds.put(hold.holdId(), new Allocation(hold, request, false));
        return hold;
    }

    private Allocation find(String holdId) throws BookingException {
        requireText(holdId, "holdId");
        Allocation allocation = holds.get(holdId);
        if (allocation == null) {
            throw new BookingException("Άγνωστη δέσμευση.", BookingException.Reason.HOLD_NOT_FOUND);
        }
        return allocation;
    }

    @Override
    public synchronized void release(String holdId) throws BookingException {
        if (settling.contains(holdId)) {
            throw new BookingException("Η δέσμευση βρίσκεται σε συναλλαγή.",
                    BookingException.Reason.INVALID_REQUEST);
        }
        if (find(holdId).issued()) {
            throw new BookingException("Απαιτείται ακύρωση.", BookingException.Reason.NOT_CANCELLABLE);
        }
        holds.remove(holdId);
    }

    @Override
    public void settle(String holdId, Optional<InventoryRequest> remaining,
            Settlement settlement) throws BookingException {
        Objects.requireNonNull(remaining, "remaining");
        Objects.requireNonNull(settlement, "settlement");
        Hold hold;
        synchronized (this) {
            if (!settling.add(holdId)) {
                throw new BookingException("Η δέσμευση βρίσκεται ήδη σε συναλλαγή.",
                        BookingException.Reason.INVALID_REQUEST);
            }
            try {
                Allocation current = find(holdId);
                hold = current.hold();
                LocalDateTime now = LocalDateTime.now(clock);
                if (!current.issued() && now.isAfter(hold.expiresAt())) {
                    holds.remove(holdId);
                    throw new BookingException("Ληγμένη δέσμευση.", BookingException.Reason.HOLD_EXPIRED);
                }
                if (remaining.isPresent()) {
                    availableAfter(hold.tripCode(), holdId, remaining.get(), now);
                }
            } catch (BookingException | RuntimeException failure) {
                settling.remove(holdId);
                throw failure;
            }
        }
        // Η συναλλαγή (π.χ. χρέωση) τρέχει εκτός του monitor του αποθέματος.
        // Η παλιά δέσμευση μένει ενεργή όσο διαρκεί, ώστε να μη δοθούν οι θέσεις αλλού.
        try {
            settlement.run();
        } catch (BookingException | RuntimeException failure) {
            synchronized (this) {
                settling.remove(holdId);
            }
            throw failure;
        }
        synchronized (this) {
            if (remaining.isEmpty()) {
                holds.remove(holdId);
            } else {
                holds.put(holdId, new Allocation(hold, remaining.get(), true));
            }
            settling.remove(holdId);
        }
    }

    private static void requireText(String value, String name) throws BookingException {
        if (value == null || value.isBlank()) {
            throw new BookingException("Το πεδίο " + name + " είναι υποχρεωτικό.",
                    BookingException.Reason.INVALID_REQUEST);
        }
    }
}
