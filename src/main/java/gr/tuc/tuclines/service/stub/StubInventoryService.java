package gr.tuc.tuclines.service.stub;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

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
 * <p>Η διαθεσιμότητα δεν μειώνεται από τις δεσμεύσεις· το stub δίνει σταθερές τιμές
 * στο GUI μέχρι να υλοποιηθεί το πραγματικό απόθεμα (L1).</p>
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

    private static final int HOLD_MINUTES = 5;

    private final Clock clock;
    private final Map<String, Hold> holds = new LinkedHashMap<>();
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
    public Availability availability(String tripCode) throws BookingException {
        requireText(tripCode, "tripCode");
        return new Availability(tripCode, SEATS, VEHICLES, true);
    }

    @Override
    public synchronized Hold hold(String tripCode, InventoryRequest request) throws BookingException {
        requireText(tripCode, "tripCode");
        if (request == null) {
            throw new BookingException("Το αίτημα δέσμευσης είναι υποχρεωτικό.", BookingException.Reason.INVALID_REQUEST);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Hold hold = new Hold("H" + (++holdSequence), tripCode, now, now.plusMinutes(HOLD_MINUTES));
        holds.put(hold.holdId(), hold);
        return hold;
    }

    @Override
    public synchronized void release(String holdId) throws BookingException {
        requireText(holdId, "holdId");
        if (holds.remove(holdId) == null) {
            throw new BookingException("Άγνωστη δέσμευση: " + holdId, BookingException.Reason.HOLD_NOT_FOUND);
        }
    }

    private static void requireText(String value, String name) throws BookingException {
        if (value == null || value.isBlank()) {
            throw new BookingException("Το πεδίο " + name + " είναι υποχρεωτικό.",
                    BookingException.Reason.INVALID_REQUEST);
        }
    }
}
