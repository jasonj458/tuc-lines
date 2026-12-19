package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.Hold;
import gr.tuc.tuclines.interfaces.InventoryRequest;
import gr.tuc.tuclines.interfaces.SeatRequest;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.simulation.SystemClock;

class TripInventoryServiceTest {

    private InMemoryDAOFactory daos;
    private TripInventoryService inventory;

    @BeforeEach
    void setUp() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        daos = ServiceFixtures.daos();
        inventory = new TripInventoryService(daos.getTripDAO());
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    private static InventoryRequest deck(int count) {
        return new InventoryRequest(List.of(new SeatRequest(SeatCategory.DECK, count)), List.of());
    }

    @Test
    void availabilityComesFromTheShipCapacity() throws BookingException {
        var availability = inventory.availability("T1");
        assertEquals(3, availability.seats(SeatCategory.DECK));
        assertEquals(1, availability.vehicles(VehicleCategory.CAR));
        assertEquals(0, availability.seats(SeatCategory.CABIN_4_BED));     // δεν υπάρχει στο πλοίο
    }

    @Test
    void holdTakesSeatsAndReleaseGivesThemBack() throws BookingException {
        Hold hold = inventory.hold("T1", deck(2), LocalDateTime.MAX);
        assertEquals(ServiceFixtures.NOW.plusMinutes(5), hold.expiresAt());
        assertEquals(1, inventory.availability("T1").seats(SeatCategory.DECK));

        inventory.release(hold.holdId());
        assertEquals(3, inventory.availability("T1").seats(SeatCategory.DECK));
    }

    @Test
    void holdNeverOverbooks() throws BookingException {
        inventory.hold("T1", deck(3), LocalDateTime.MAX);
        BookingException e = assertThrows(BookingException.class,
                () -> inventory.hold("T1", deck(1), LocalDateTime.MAX));
        assertEquals(BookingException.Reason.NO_AVAILABILITY, e.reason());
    }

    @Test
    void allOrNothingWhenOnePartDoesNotFit() throws BookingException {
        // 1 κατάστρωμα χωράει, 2 αυτοκίνητα όχι: δεν δεσμεύεται τίποτα (BR-07).
        var request = new InventoryRequest(List.of(new SeatRequest(SeatCategory.DECK, 2)), List.of(
                new VehicleRequest(VehicleCategory.CAR, "ΧΝΑ1111", 0),
                new VehicleRequest(VehicleCategory.CAR, "ΧΝΑ2222", 1)));
        assertThrows(BookingException.class, () -> inventory.hold("T1", request, LocalDateTime.MAX));
        assertEquals(3, inventory.availability("T1").seats(SeatCategory.DECK));
    }

    @Test
    void expiredHoldFreesItsSeatsWithTheSharedClock() throws BookingException {
        Hold hold = inventory.hold("T1", deck(3), LocalDateTime.MAX);
        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusMinutes(6));

        assertEquals(3, inventory.availability("T1").seats(SeatCategory.DECK));
        BookingException e = assertThrows(BookingException.class,
                () -> inventory.settle(hold.holdId(), Optional.of(deck(3)), () -> { }));
        assertEquals(BookingException.Reason.HOLD_NOT_FOUND, e.reason());
    }

    @Test
    void failedSettlementKeepsTheHoldUnchanged() throws BookingException {
        Hold hold = inventory.hold("T1", deck(2), LocalDateTime.MAX);
        assertThrows(BookingException.class, () -> inventory.settle(hold.holdId(), Optional.of(deck(2)), () -> {
            throw new BookingException("άρνηση", BookingException.Reason.PAYMENT_FAILED);
        }));
        assertEquals(1, inventory.availability("T1").seats(SeatCategory.DECK));
        inventory.release(hold.holdId());       // είναι ακόμη απλή δέσμευση
    }

    @Test
    void settledSeatsDoNotExpireAndCancelFreesThem() throws BookingException {
        Hold hold = inventory.hold("T1", deck(2), LocalDateTime.MAX);
        inventory.settle(hold.holdId(), Optional.of(deck(2)), () -> { });
        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusHours(1));
        assertEquals(1, inventory.availability("T1").seats(SeatCategory.DECK));

        inventory.settle(hold.holdId(), Optional.of(deck(1)), () -> { });     // μερική ακύρωση
        assertEquals(2, inventory.availability("T1").seats(SeatCategory.DECK));
        inventory.settle(hold.holdId(), Optional.empty(), () -> { });         // πλήρης ακύρωση
        assertEquals(3, inventory.availability("T1").seats(SeatCategory.DECK));
    }

    @Test
    void cancelledTripClosesSales() throws BookingException {
        daos.getTripDAO().findById("T1").orElseThrow().setStatus(TripStatus.CANCELLED);
        assertFalse(inventory.availability("T1").salesOpen());
        BookingException e = assertThrows(BookingException.class,
                () -> inventory.hold("T1", deck(1), LocalDateTime.MAX));
        assertEquals(BookingException.Reason.SALES_CLOSED, e.reason());
    }

    @Test
    void holdCannotBeIssuedAfterTheTripIsCancelled() throws BookingException {
        Hold hold = inventory.hold("T1", deck(1), LocalDateTime.MAX);
        daos.getTripDAO().findById("T1").orElseThrow().setStatus(TripStatus.CANCELLED);
        boolean[] charged = {false};
        BookingException e = assertThrows(BookingException.class,
                () -> inventory.settle(hold.holdId(), Optional.of(deck(1)), () -> charged[0] = true));
        assertEquals(BookingException.Reason.SALES_CLOSED, e.reason());
        assertFalse(charged[0]);                    // καμία χρέωση
    }
}
