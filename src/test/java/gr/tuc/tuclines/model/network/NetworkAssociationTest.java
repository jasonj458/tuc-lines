package gr.tuc.tuclines.model.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class NetworkAssociationTest {

    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2027, 7, 5, 21, 0);

    private static Ship ship() {
        return new Ship("S1", null, null);
    }

    private static Route route(String code) {
        return new Route(code, null, null, null, null, null, Boolean.TRUE,
                new Port("DEP", null, null, null), new Port("ARR", null, null, null), ship());
    }

    private static Trip trip(String code, Route route) {
        return route.scheduleTrip(code, DEPARTURE, DEPARTURE.plusHours(9), ship());
    }

    /** Δημιουργεί και καταχωρίζει, όπως κάνει το TripDAO.save. */
    private static Trip stored(String code, Route route) {
        Trip trip = trip(code, route);
        route.attachTrip(trip);
        return trip;
    }

    private static void runTogether(Runnable first, Runnable second) throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Thread firstThread = concurrent(ready, start, first, failure);
        Thread secondThread = concurrent(ready, start, second, failure);
        firstThread.start();
        secondThread.start();
        ready.await();
        start.countDown();
        firstThread.join();
        secondThread.join();

        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
    }

    private static Thread concurrent(CountDownLatch ready, CountDownLatch start, Runnable action,
            AtomicReference<Throwable> failure) {
        Thread thread = new Thread(() -> {
            try {
                ready.countDown();
                start.await();
                action.run();
            } catch (Throwable throwable) {
                failure.compareAndSet(null, throwable);
            }
        });
        thread.setDaemon(true);
        return thread;
    }

    @Test
    void scheduledTripIsNotListedUntilAttached() {
        Route route = route("R1");

        Trip trip = trip("T1", route);

        assertSame(route, trip.getRoute());
        assertTrue(route.getTrips().isEmpty());

        route.attachTrip(trip);
        route.attachTrip(trip);

        assertEquals(1, route.getTrips().size());
        assertSame(trip, route.getTrips().get(0));
    }

    @Test
    void changeShipReplacesTheShipOfTheTrip() {
        Trip trip = trip("T1", route("R1"));
        Ship replacement = new Ship("S2", null, null);

        trip.changeShip(replacement);

        assertSame(replacement, trip.getShip());
    }

    @Test
    void changeShipRejectsNullAndKeepsTheCurrentShip() {
        Trip trip = trip("T1", route("R1"));
        Ship current = trip.getShip();

        assertThrows(NullPointerException.class, () -> trip.changeShip(null));
        assertSame(current, trip.getShip());
    }

    @Test
    void attachTripRejectsTripOfAnotherRoute() {
        Route route = route("R1");
        Trip foreign = trip("T1", route("R2"));

        assertThrows(IllegalArgumentException.class, () -> route.attachTrip(foreign));
        assertTrue(route.getTrips().isEmpty());
    }

    @Test
    void attachTripRejectsSecondInstanceWithSameCode() {
        Route route = route("R1");
        Trip first = trip("T1", route);
        Trip second = trip("T1", route);
        route.attachTrip(first);

        assertThrows(IllegalArgumentException.class, () -> route.attachTrip(second));
        assertEquals(List.of(first), route.getTrips());
    }

    @Test
    void scheduledTripStartsScheduledWithOriginalDeparture() {
        Trip trip = trip("T1", route("R1"));

        assertEquals(TripStatus.SCHEDULED, trip.getStatus());
        assertEquals(DEPARTURE, trip.getOriginalDepartureDateTime());
        assertEquals(DEPARTURE, trip.getDepartureDateTime());
    }

    @Test
    void scheduleTripRejectsMissingRequiredValues() {
        Route route = route("R1");

        assertThrows(NullPointerException.class, () -> route.scheduleTrip(null, DEPARTURE, DEPARTURE, ship()));
        assertThrows(NullPointerException.class, () -> route.scheduleTrip("T1", DEPARTURE, DEPARTURE, null));
        assertTrue(route.getTrips().isEmpty());
    }

    @Test
    void duplicateTripCodeIsRejectedAndOriginalKept() {
        Route route = route("R1");
        Trip original = stored("T1", route);

        assertThrows(IllegalArgumentException.class, () -> trip("T1", route));

        assertEquals(1, route.getTrips().size());
        assertSame(original, route.getTrips().get(0));
        assertSame(route, original.getRoute());
    }

    @Test
    void sameTripCodeOnDifferentRoutesIsAllowed() {
        Trip first = stored("T1", route("R1"));
        Trip second = stored("T1", route("R2"));

        assertEquals(1, first.getRoute().getTrips().size());
        assertEquals(1, second.getRoute().getTrips().size());
    }

    @Test
    void concurrentSchedulesWithSameCodeRegisterOnlyOne() throws InterruptedException {
        Route route = route("R1");
        AtomicInteger rejected = new AtomicInteger();
        Runnable schedule = () -> {
            try {
                stored("T1", route);
            } catch (IllegalArgumentException duplicate) {
                rejected.incrementAndGet();
            }
        };

        runTogether(schedule, schedule);

        assertEquals(1, route.getTrips().size());
        assertEquals(1, rejected.get());
    }

    @Test
    void removingTripKeepsItsRouteButFreesTheCode() {
        Route route = route("R1");
        Trip trip = stored("T1", route);

        route.removeTrip(trip);

        assertSame(route, trip.getRoute());
        assertFalse(route.getTrips().contains(trip));
        assertSame(route, trip("T1", route).getRoute());
    }

    @Test
    void removeTripWithSameCodeButDifferentInstanceIsIgnored() {
        Route route = route("R1");
        Trip stored = stored("T1", route);
        Trip other = stored("T1", route("R2"));

        route.removeTrip(other);

        assertEquals(1, route.getTrips().size());
        assertSame(stored, route.getTrips().get(0));
    }

    @Test
    void tripsViewCannotBeModifiedDirectly() {
        Route route = route("R1");

        assertThrows(UnsupportedOperationException.class,
                () -> route.getTrips().add(trip("T2", route("R2"))));
    }
}
