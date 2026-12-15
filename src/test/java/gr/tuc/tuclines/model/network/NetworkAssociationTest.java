package gr.tuc.tuclines.model.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NetworkAssociationTest {

    private static Ship ship() {
        return new Ship("S1", null, null);
    }

    private static Route route(String code) {
        return new Route(code, null, null, null, null, null, Boolean.TRUE,
                new Port("DEP", null, null, null), new Port("ARR", null, null, null), ship());
    }

    private static Trip trip(String code, Route route, Ship ship) {
        return new Trip(code, null, null, null, null, null, null, TripStatus.SCHEDULED, route, ship);
    }

    private static Trip trip(String code, Route route) {
        return trip(code, route, ship());
    }

    @Test
    void constructorRegistersTripWithItsRoute() {
        Route route = route("R1");

        Trip trip = trip("T1", route);

        assertSame(route, trip.getRoute());
        assertEquals(1, route.getTrips().size());
        assertSame(trip, route.getTrips().get(0));
    }

    @Test
    void constructorRejectsMissingRequiredLinks() {
        assertThrows(NullPointerException.class, () -> trip("T1", null, ship()));
        assertThrows(NullPointerException.class, () -> trip("T1", route("R1"), null));
    }

    @Test
    void addingTripWithConflictingRouteIsRejected() {
        Route first = route("R1");
        Route second = route("R2");
        Trip trip = trip("T1", first);

        assertThrows(IllegalArgumentException.class, () -> second.addTrip(trip));
        assertSame(first, trip.getRoute());
        assertFalse(second.getTrips().contains(trip));
    }

    @Test
    void addingSameCodeReplacesStoredTripAndReconcilesLinks() {
        Route route = route("R1");
        Trip old = trip("T1", route);

        Trip replacement = trip("T1", route);

        assertEquals(1, route.getTrips().size());
        assertSame(replacement, route.getTrips().get(0));
        assertNull(old.getRoute());
        assertSame(route, replacement.getRoute());
    }

    @Test
    void removeTripWithSameCodeButDifferentInstanceIsIgnored() {
        Route route = route("R1");
        Trip stored = trip("T1", route);
        Trip other = trip("T1", route("R2"));

        route.removeTrip(other);

        assertEquals(1, route.getTrips().size());
        assertSame(stored, route.getTrips().get(0));
        assertSame(route, stored.getRoute());
    }

    @Test
    void moveToTransfersBothSidesWithoutDetaching() {
        Route first = route("R1");
        Route second = route("R2");
        Trip trip = trip("T1", first);

        trip.moveTo(second);

        assertSame(second, trip.getRoute());
        assertFalse(first.getTrips().contains(trip));
        assertTrue(second.getTrips().contains(trip));
    }

    @Test
    void moveToReplacesSameCodeTripOnTargetRoute() {
        Route first = route("R1");
        Route second = route("R2");
        Trip moving = trip("T1", first);
        Trip existingOnTarget = trip("T1", second);

        moving.moveTo(second);

        assertEquals(1, second.getTrips().size());
        assertSame(moving, second.getTrips().get(0));
        assertNull(existingOnTarget.getRoute());
        assertSame(second, moving.getRoute());
        assertFalse(first.getTrips().contains(moving));
    }

    @Test
    void moveToRejectsNullRoute() {
        Trip trip = trip("T1", route("R1"));

        assertThrows(NullPointerException.class, () -> trip.moveTo(null));
    }

    @Test
    void removingTripDetachesBothSides() {
        Route route = route("R1");
        Trip trip = trip("T1", route);

        route.removeTrip(trip);

        assertNull(trip.getRoute());
        assertFalse(route.getTrips().contains(trip));
    }

    @Test
    void duplicateAddIsNoOp() {
        Route route = route("R1");
        Trip trip = trip("T1", route);

        route.addTrip(trip);

        assertEquals(1, route.getTrips().size());
    }

    @Test
    void tripsViewCannotBeModifiedDirectly() {
        Route route = route("R1");

        assertThrows(UnsupportedOperationException.class,
                () -> route.getTrips().add(trip("T2", route("R2"))));
    }
}
