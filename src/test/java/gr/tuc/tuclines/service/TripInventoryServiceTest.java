package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.Hold;
import gr.tuc.tuclines.interfaces.InventoryRequest;
import gr.tuc.tuclines.interfaces.SeatRequest;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Trip;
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

    @Test
    void aggregatedSeatRequestsDoNotOverflowInteger() throws BookingException {
        var overflow = new InventoryRequest(
                List.of(new SeatRequest(SeatCategory.DECK, Integer.MAX_VALUE),
                        new SeatRequest(SeatCategory.DECK, Integer.MAX_VALUE)),
                List.of());
        BookingException e = assertThrows(BookingException.class,
                () -> inventory.hold("T1", overflow, LocalDateTime.MAX));
        assertEquals(BookingException.Reason.NO_AVAILABILITY, e.reason());
        assertEquals(3, inventory.availability("T1").seats(SeatCategory.DECK));
    }

    @Test
    void slowSettlementOnOneTripDoesNotBlockAvailabilityOnAnotherTrip() throws Exception {
        Route route = daos.getTripDAO().findById("T1").orElseThrow().getRoute();
        Trip second = route.scheduleTrip("T2", ServiceFixtures.DEPARTURE.plusDays(1),
                ServiceFixtures.DEPARTURE.plusDays(1).plusHours(9), route.getDefaultShip());
        daos.getTripDAO().save("T2", second);

        Hold hold = inventory.hold("T1", deck(1), LocalDateTime.MAX);
        var settlementStarted = new CountDownLatch(1);
        var releaseSettlement = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var settleFuture = pool.submit(() -> {
                inventory.settle(hold.holdId(), Optional.of(deck(1)), () -> {
                    settlementStarted.countDown();
                    try {
                        if (!releaseSettlement.await(5, TimeUnit.SECONDS)) {
                            throw new AssertionError("settlement timed out");
                        }
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(interrupted);
                    }
                });
                return null;
            });
            if (!settlementStarted.await(3, TimeUnit.SECONDS)) {
                throw new AssertionError("settlement did not start");
            }
            var t2Future = pool.submit(() -> inventory.availability("T2"));
            var t1Future = pool.submit(() -> inventory.availability("T1"));
            assertEquals(3, t2Future.get(500, TimeUnit.MILLISECONDS).seats(SeatCategory.DECK));
            assertEquals(2, t1Future.get(500, TimeUnit.MILLISECONDS).seats(SeatCategory.DECK));
            releaseSettlement.countDown();
            settleFuture.get(3, TimeUnit.SECONDS);
        } finally {
            releaseSettlement.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void settlingHoldIsNotEvictedOnExpiryAndReservesUpgradeCapacity() throws Exception {
        Hold hold = inventory.hold("T1", deck(1), LocalDateTime.MAX);
        InventoryRequest upgrade = new InventoryRequest(
                List.of(new SeatRequest(SeatCategory.CABIN_2_BED, 1)), List.of());
        var settlementStarted = new CountDownLatch(1);
        var releaseSettlement = new CountDownLatch(1);
        var pool = Executors.newSingleThreadExecutor();
        try {
            var settleFuture = pool.submit(() -> {
                inventory.settle(hold.holdId(), Optional.of(upgrade), () -> {
                    settlementStarted.countDown();
                    try {
                        if (!releaseSettlement.await(5, TimeUnit.SECONDS)) {
                            throw new AssertionError("settlement timed out");
                        }
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(interrupted);
                    }
                    throw new BookingException("άρνηση", BookingException.Reason.PAYMENT_FAILED);
                });
                return null;
            });
            if (!settlementStarted.await(3, TimeUnit.SECONDS)) {
                throw new AssertionError("settlement did not start");
            }
            // Η ώρα περνάει τη λήξη, αλλά η δέσμευση εκκαθαρίζεται και δεν χάνεται·
            // ταυτόχρονα και το παλιό κατάστρωμα και η νέα καμπίνα μένουν προστατευμένα.
            SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusMinutes(6));
            var during = inventory.availability("T1");
            assertEquals(2, during.seats(SeatCategory.DECK));
            assertEquals(0, during.seats(SeatCategory.CABIN_2_BED));
            assertEquals(BookingException.Reason.NO_AVAILABILITY,
                    assertThrows(BookingException.class, () -> inventory.hold("T1", upgrade, LocalDateTime.MAX))
                            .reason());

            releaseSettlement.countDown();
            BookingException failure = assertThrows(BookingException.class, () -> {
                try {
                    settleFuture.get(3, TimeUnit.SECONDS);
                } catch (java.util.concurrent.ExecutionException ex) {
                    throw ex.getCause();
                }
            });
            assertEquals(BookingException.Reason.PAYMENT_FAILED, failure.reason());
            // Αφού απέτυχε η αναβάθμιση, η καμπίνα ελευθερώνεται, ενώ η ληγμένη αρχική δέσμευση καθαρίζεται.
            assertEquals(1, inventory.availability("T1").seats(SeatCategory.CABIN_2_BED));
        } finally {
            releaseSettlement.countDown();
            pool.shutdownNow();
        }
    }
}
